//! OpenGL ES 2.0 çağrıları. Yalnız Android'de bağlanır; başka sistemde boş gövdeler vardır (sunucu ve denetim derlemesi için).
#![allow(non_snake_case, clippy::too_many_arguments)]
use std::ffi::{c_char, c_void};

macro_rules! graphics {
    ($($name:ident($($arg:ident: $kind:ty),*) $(-> $back:ty)?;)*) => {
        #[cfg(target_os = "android")]
        #[link(name = "GLESv2")]
        extern "C" { $(pub fn $name($($arg: $kind),*) $(-> $back)?;)* }
        $(
            /// # Safety
            /// Etkin bir çizim bağlamı gerekir.
            #[cfg(not(target_os = "android"))]
            pub unsafe fn $name($(_: $kind),*) $(-> $back)? { $(<$back>::default())? }
        )*
    };
}

graphics! {
    glCreateShader(kind: u32) -> u32;
    glShaderSource(shader: u32, count: i32, text: *const *const c_char, length: *const i32);
    glCompileShader(shader: u32);
    glGetShaderiv(shader: u32, name: u32, out: *mut i32);
    glGetShaderInfoLog(shader: u32, size: i32, length: *mut i32, out: *mut c_char);
    glDeleteShader(shader: u32);
    glCreateProgram() -> u32;
    glAttachShader(program: u32, shader: u32);
    glBindAttribLocation(program: u32, index: u32, name: *const c_char);
    glLinkProgram(program: u32);
    glGetProgramiv(program: u32, name: u32, out: *mut i32);
    glUseProgram(program: u32);
    glGetUniformLocation(program: u32, name: *const c_char) -> i32;
    glUniform1i(place: i32, a: i32);
    glUniform4f(place: i32, a: f32, b: f32, c: f32, d: f32);
    glUniform3fv(place: i32, count: i32, data: *const f32);
    glUniform4fv(place: i32, count: i32, data: *const f32);
    glGenBuffers(count: i32, out: *mut u32);
    glBindBuffer(target: u32, buffer: u32);
    glBufferData(target: u32, size: isize, data: *const c_void, usage: u32);
    glVertexAttribPointer(index: u32, size: i32, kind: u32, normal: u8, stride: i32, offset: *const c_void);
    glEnableVertexAttribArray(index: u32);
    glDisableVertexAttribArray(index: u32);
    glDrawArrays(mode: u32, first: i32, count: i32);
    glDrawElements(mode: u32, count: i32, kind: u32, offset: *const c_void);
    glActiveTexture(unit: u32);
    glBindTexture(target: u32, texture: u32);
    glGenTextures(count: i32, out: *mut u32);
    glDeleteTextures(count: i32, textures: *const u32);
    glTexImage2D(target: u32, level: i32, inner: i32, width: i32, height: i32, border: i32, format: u32, kind: u32, data: *const c_void);
    glTexSubImage2D(target: u32, level: i32, x: i32, y: i32, width: i32, height: i32, format: u32, kind: u32, data: *const c_void);
    glTexParameteri(target: u32, name: u32, value: i32);
    glGenFramebuffers(count: i32, out: *mut u32);
    glBindFramebuffer(target: u32, buffer: u32);
    glFramebufferTexture2D(target: u32, place: u32, kind: u32, texture: u32, level: i32);
    glEnable(what: u32);
    glDisable(what: u32);
    glBlendFunc(source: u32, target: u32);
    glColorMask(r: u8, g: u8, b: u8, a: u8);
    glClearColor(r: f32, g: f32, b: f32, a: f32);
    glClear(mask: u32);
    glViewport(x: i32, y: i32, width: i32, height: i32);
    glScissor(x: i32, y: i32, width: i32, height: i32);
    glFinish();
}

pub const TRIANGLES: u32 = 4;
pub const TRIANGLE_STRIP: u32 = 5;
pub const UNSIGNED_BYTE: u32 = 0x1401;
pub const UNSIGNED_SHORT: u32 = 0x1403;
pub const FLOAT: u32 = 0x1406;
pub const RGBA: u32 = 0x1908;
pub const TEXTURE_2D: u32 = 0x0DE1;
pub const TEXTURE_0: u32 = 0x84C0;
pub const MAG_FILTER: u32 = 0x2800;
pub const MIN_FILTER: u32 = 0x2801;
pub const WRAP_S: u32 = 0x2802;
pub const WRAP_T: u32 = 0x2803;
pub const NEAREST: i32 = 0x2600;
pub const LINEAR: i32 = 0x2601;
pub const CLAMP: i32 = 0x812F;
pub const REPEAT: i32 = 0x2901;
pub const ARRAY_BUFFER: u32 = 0x8892;
pub const INDEX_BUFFER: u32 = 0x8893;
pub const STREAM_DRAW: u32 = 0x88E0;
pub const STATIC_DRAW: u32 = 0x88E4;
pub const FRAMEBUFFER: u32 = 0x8D40;
pub const COLOR_ATTACHMENT: u32 = 0x8CE0;
pub const VERTEX_SHADER: u32 = 0x8B31;
pub const FRAGMENT_SHADER: u32 = 0x8B30;
pub const COMPILE_STATUS: u32 = 0x8B81;
pub const LINK_STATUS: u32 = 0x8B82;
pub const BLEND: u32 = 0x0BE2;
pub const SCISSOR_TEST: u32 = 0x0C11;
pub const COLOR_BIT: u32 = 0x4000;
pub const ZERO: u32 = 0;
pub const ONE: u32 = 1;
pub const DST_ALPHA: u32 = 0x0304;
pub const ONE_MINUS_SRC_ALPHA: u32 = 0x0303;
