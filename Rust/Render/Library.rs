//! Ekran kartı çizicisi. Kotlin bir karenin çizim komutlarını sayı dizisi olarak yazar; burada üçgenlere çevrilir, aynı doku ve
//! ayardaki parçalar tek çağrıda toplanır ve tek seferde ekran kartına gönderilir.

#[path = "Acting.rs"]
mod acting;
#[path = "Film.rs"]
mod film;
#[path = "Graphics.rs"]
mod graphics;
#[path = "Outline.rs"]
mod outline;
#[path = "Relief.rs"]
mod relief;
#[path = "Renderer.rs"]
mod renderer;

pub use film::Film;
pub use relief::{relief, Piece};
pub use renderer::{Counters, Renderer};
