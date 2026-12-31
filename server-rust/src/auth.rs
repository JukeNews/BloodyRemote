use rand::rngs::OsRng;
use rand::RngCore;
use sha2::{Digest, Sha256};
use std::collections::{HashMap, HashSet};
use std::time::{Duration, Instant};

pub const ACTIVE_WINDOW: Duration = Duration::from_secs(60);
const MAX_PAIRED_TOKENS: usize = 64;

fn constant_time_eq(a: &[u8], b: &[u8]) -> bool {
    let mut diff = a.len() ^ b.len();
    for i in 0..a.len().min(b.len()) {
        diff |= (a[i] ^ b[i]) as usize;
    }
    diff == 0
}

pub struct AuthState {
    pub pin: String,
    tokens: HashSet<String>,
    seen: HashMap<String, Instant>,
    next_seq: u64,
}

pub fn hex_of_bytes(data: &[u8]) -> String {
    const DIGITS: &[u8; 16] = b"0123456789abcdef";
    let mut out = String::with_capacity(data.len() * 2);
    for &b in data {
        out.push(DIGITS[(b >> 4) as usize] as char);
        out.push(DIGITS[(b & 0x0F) as usize] as char);
    }
    out
}

pub fn hash_token(token: &str) -> String {
    let digest = Sha256::digest(token.as_bytes());
    hex_of_bytes(&digest)
}

pub fn format_pin(n: u64) -> String {
    format!("{:06}", n % 1_000_000)
}

impl AuthState {
    pub fn new_with_pin(pin: String) -> Self {
        Self {
            pin,
            tokens: HashSet::new(),
            seen: HashMap::new(),
            next_seq: 1,
        }
    }

    pub fn pair(&mut self, pin: &str, _device: &str, _salt: u64) -> Option<String> {
        if !constant_time_eq(pin.as_bytes(), self.pin.as_bytes()) {
            return None;
        }
        if self.tokens.len() >= MAX_PAIRED_TOKENS {
            // Evict least-recently-seen token to prevent unbounded growth.
            if let Some(oldest) = self
                .seen
                .iter()
                .min_by_key(|(_, &t)| t)
                .map(|(k, _)| k.clone())
            {
                self.seen.remove(&oldest);
                self.tokens.remove(&oldest);
            }
        }
        self.next_seq += 1;
        let mut raw_bytes = [0u8; 32];
        OsRng.fill_bytes(&mut raw_bytes);
        let raw_token = hex_of_bytes(&raw_bytes);
        let hashed = hash_token(&raw_token);
        self.seen.insert(hashed.clone(), Instant::now());
        self.tokens.insert(hashed);
        Some(raw_token)
    }

    pub fn verify(&mut self, token: &str) -> bool {
        if token.is_empty() {
            return false;
        }
        let hashed = hash_token(token);
        if self.tokens.contains(&hashed) {
            self.seen.insert(hashed, Instant::now());
            return true;
        }
        false
    }

    pub fn active_count(&self, window: Duration) -> i32 {
        let now = Instant::now();
        self.seen
            .values()
            .filter(|&&last| now.saturating_duration_since(last) <= window)
            .count() as i32
    }

    pub fn total_paired(&self) -> i32 {
        self.tokens.len() as i32
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn pair_and_verify() {
        let mut auth = AuthState::new_with_pin("123456".to_string());
        assert!(auth.pair("000000", "phone", 42).is_none());
        let tok = auth.pair("123456", "phone", 42).expect("valid pin");
        assert_eq!(tok.len(), 64);
        assert!(auth.verify(&tok));
        assert!(!auth.verify("wrong-token"));
        assert_eq!(auth.active_count(ACTIVE_WINDOW), 1);
        assert_eq!(auth.total_paired(), 1);
        assert_eq!(format_pin(42), "000042");
    }
}
