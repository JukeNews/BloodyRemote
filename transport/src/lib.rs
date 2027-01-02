use ring::{aead, digest, hmac};
use std::sync::Once;
use std::{
    net::TcpListener,
    sync::{Arc, Mutex, OnceLock},
    time::Duration,
};
use tokio::{io::copy_bidirectional, net::TcpStream, sync::Semaphore, time::timeout};
use tokio_rustls::{
    rustls::{pki_types::PrivatePkcs8KeyDer, ServerConfig},
    TlsAcceptor,
};

static LABEL: OnceLock<std::ffi::CString> = OnceLock::new();

#[no_mangle]
pub extern "C" fn br_label() -> *const std::ffi::c_char {
    LABEL.get().map_or(std::ptr::null(), |s| s.as_ptr())
}

// Each host process has a fresh PIN, pairing table and TLS identity.
#[no_mangle]
pub extern "C" fn br_start(port: u16) {
    static START: Once = Once::new();
    START.call_once(|| {
        let _ = std::thread::Builder::new()
            .name("br-tls".into())
            .spawn(move || {
                if let Err(e) = listen(port) {
                    eprintln!("TLS unavailable: {e}");
                }
            });
    });
}

fn listen(port: u16) -> Result<(), Box<dyn std::error::Error>> {
    let listener = TcpListener::bind((std::net::Ipv4Addr::UNSPECIFIED, 9523))?;
    listener.set_nonblocking(true)?;
    let identity = rcgen::generate_simple_self_signed(vec!["bloodyremote.local".into()])?;
    let der = identity.cert.der().clone();
    let hash = digest::digest(&digest::SHA256, &der);
    let label = hash.as_ref()[..10]
        .chunks(2)
        .map(|x| format!("{:02X}{:02X}", x[0], x[1]))
        .collect::<Vec<_>>()
        .join(" ");
    let config = ServerConfig::builder_with_provider(Arc::new(
        tokio_rustls::rustls::crypto::aws_lc_rs::default_provider(),
    ))
    .with_safe_default_protocol_versions()?
    .with_no_client_auth()
    .with_single_cert(
        vec![der],
        PrivatePkcs8KeyDer::from(identity.signing_key.serialize_der()).into(),
    )?;
    let acceptor = TlsAcceptor::from(Arc::new(config));
    let slots = Arc::new(Semaphore::new(48));
    tokio::runtime::Builder::new_current_thread()
        .enable_all()
        .build()?
        .block_on(async move {
            let listener = tokio::net::TcpListener::from_std(listener)?;
            println!("TLS 9523: {label}");
            let _ = LABEL.set(std::ffi::CString::new(label)?);
            loop {
                let (stream, _) = match listener.accept().await {
                    Ok(v) => v,
                    Err(_) => {
                        tokio::time::sleep(Duration::from_millis(100)).await;
                        continue;
                    }
                };
                let Ok(slot) = slots.clone().try_acquire_owned() else {
                    continue;
                };
                let tls = acceptor.clone();
                tokio::spawn(async move {
                    let _slot = slot;
                    let _ = stream.set_nodelay(true);
                    let Ok(Ok(mut client)) =
                        timeout(Duration::from_secs(5), tls.accept(stream)).await
                    else {
                        return;
                    };
                    let Ok(mut local) =
                        TcpStream::connect((std::net::Ipv4Addr::LOCALHOST, port)).await
                    else {
                        return;
                    };
                    let _ = local.set_nodelay(true);
                    let _ = timeout(
                        Duration::from_secs(300),
                        copy_bidirectional(&mut client, &mut local),
                    )
                    .await;
                });
            }
        })
}

struct Session {
    key: aead::LessSafeKey,
    last: u64,
}
static SESSIONS: Mutex<Vec<Session>> = Mutex::new(Vec::new());

fn session(token: &[u8]) -> Session {
    let key = hmac::Key::new(hmac::HMAC_SHA256, token);
    let bytes = hmac::sign(&key, b"BloodyRemote UDP v1");
    Session {
        key: aead::LessSafeKey::new(
            aead::UnboundKey::new(&aead::AES_256_GCM, bytes.as_ref()).unwrap(),
        ),
        last: 0,
    }
}

/// # Safety
/// token points to 64 readable bytes from the host pairing table.
#[no_mangle]
pub unsafe extern "C" fn br_register(token: *const u8, slot: usize) {
    let Ok(mut sessions) = SESSIONS.lock() else {
        return;
    };
    let item = session(std::slice::from_raw_parts(token, 64));
    if slot == sessions.len() && slot < 32 {
        sessions.push(item);
    } else if let Some(s) = sessions.get_mut(slot) {
        *s = item;
    }
}

// 12-byte nonce (random prefix + monotonic clock), 9-byte input, 16-byte tag.
// Only advance the replay counter after successful authentication.
fn decode(sessions: &mut [Session], packet: &[u8; 37]) -> Option<[i32; 3]> {
    let seq = u64::from_be_bytes(packet[4..12].try_into().ok()?);
    for s in sessions {
        if seq <= s.last {
            continue;
        }
        let nonce = aead::Nonce::try_assume_unique_for_key(&packet[..12]).ok()?;
        let mut body: [u8; 25] = packet[12..].try_into().ok()?;
        if let Ok(data) = s.key.open_in_place(nonce, aead::Aad::empty(), &mut body) {
            s.last = seq;
            return Some([
                data[0] as i32,
                i32::from_be_bytes(data[1..5].try_into().ok()?),
                i32::from_be_bytes(data[5..9].try_into().ok()?),
            ]);
        }
    }
    None
}

/// # Safety
/// packet points to 37 readable bytes, output to three writable i32s.
#[no_mangle]
pub unsafe extern "C" fn br_input(packet: *const [u8; 37], output: *mut [i32; 3]) -> i32 {
    let Ok(mut sessions) = SESSIONS.lock() else {
        return 0;
    };
    if let Some(values) = decode(&mut sessions, &*packet) {
        *output = values;
        1
    } else {
        0
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn java_packet_authentication_and_replay() {
        // SecureLink.packet, synthetic fixture, sequence 1.
        let hex = "755554560000000000000001850165c67bbcc558365d156a4f501fa778f297bfc3b4b1715e";
        let packet: [u8; 37] =
            std::array::from_fn(|i| u8::from_str_radix(&hex[2 * i..2 * i + 2], 16).unwrap());
        let mut sessions = [session(&[b'y'; 64]), session(&[b'x'; 64])];
        for i in 0..37 {
            let mut bad = packet;
            bad[i] ^= 1;
            assert_eq!(decode(&mut sessions, &bad), None);
        }
        assert_eq!(decode(&mut sessions, &packet), Some([77, -4, 17]));
        assert_eq!(decode(&mut sessions, &packet), None);
    }
}
