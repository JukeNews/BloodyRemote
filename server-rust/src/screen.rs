use jpeg_encoder::{ColorType, Encoder, SamplingFactor};
use serde::Serialize;

use crate::ffi;

#[derive(Serialize)]
pub struct ScreenMetaResp {
    pub ok: bool,
    pub width: i32,
    pub height: i32,
    pub cursor_x: i32,
    pub cursor_y: i32,
    pub is_text_cursor: bool,
}

pub fn capture_jpeg(max_w: i32, quality: u8) -> Option<Vec<u8>> {
    let src_w = ffi::screen_width();
    let src_h = ffi::screen_height();
    if src_w <= 0 || src_h <= 0 {
        return None;
    }
    let dst_w = src_w.min(max_w);
    let dst_h = ((src_h as i64 * dst_w as i64) / src_w as i64) as i32;
    if dst_w <= 0 || dst_h <= 0 {
        return None;
    }

    let mut rgba = vec![0u8; (dst_w as usize) * (dst_h as usize) * 4];
    if !ffi::capture_screen_rgba(&mut rgba, dst_w, dst_h) {
        return None;
    }

    let mut out = Vec::with_capacity((dst_w as usize) * (dst_h as usize) / 2);
    let mut enc = Encoder::new(&mut out, quality);
    enc.set_sampling_factor(SamplingFactor::F_2_2);
    enc.encode(&rgba, dst_w as u16, dst_h as u16, ColorType::Rgba)
        .ok()?;
    Some(out)
}
