//! Çokgen ve çizgi geometrisi: iç bölme (kulak kesme) ve kalın çizgi şeridi.

pub type Point = [f32; 2];

fn cross(a: Point, b: Point, c: Point) -> f32 {
    (b[0] - a[0]) * (c[1] - a[1]) - (b[1] - a[1]) * (c[0] - a[0])
}

fn inside(p: Point, a: Point, b: Point, c: Point) -> bool {
    let (d, e, f) = (cross(a, b, p), cross(b, c, p), cross(c, a, p));
    (d >= 0.0 && e >= 0.0 && f >= 0.0) || (d <= 0.0 && e <= 0.0 && f <= 0.0)
}

/// Kapalı çokgeni üçgenlere böler; dönen sayılar köşe sırasıdır.
pub fn fill(points: &[Point], left: &mut Vec<u16>, out: &mut Vec<u16>) {
    out.clear();
    left.clear();
    let count = points.len();
    if count < 3 {
        return;
    }
    let area: f32 = (0..count)
        .map(|i| {
            let (a, b) = (points[i], points[(i + 1) % count]);
            a[0] * b[1] - b[0] * a[1]
        })
        .sum();
    let turn = if area >= 0.0 { 1.0 } else { -1.0 };
    let convex = (0..count).all(|i| {
        cross(points[i], points[(i + 1) % count], points[(i + 2) % count]) * turn >= -0.01
    });
    if convex {
        for i in 1..count as u16 - 1 {
            out.extend([0, i, i + 1]);
        }
        return;
    }
    left.extend(0..count as u16);
    while left.len() > 3 {
        let size = left.len();
        let ear = (0..size).find(|&i| {
            let (p, q, r) = (left[(i + size - 1) % size], left[i], left[(i + 1) % size]);
            let (a, b, c) = (points[p as usize], points[q as usize], points[r as usize]);
            cross(a, b, c) * turn > 0.0
                && !left
                    .iter()
                    .any(|&o| o != p && o != q && o != r && inside(points[o as usize], a, b, c))
        });
        // kendini kesen çokgende kulak bulunmayabilir: kalan yelpaze olarak doldurulur
        let Some(i) = ear else { break };
        out.extend([left[(i + size - 1) % size], left[i], left[(i + 1) % size]]);
        left.remove(i);
    }
    for i in 1..left.len() - 1 {
        out.extend([left[0], left[i], left[i + 1]]);
    }
}

/// Kalın çizginin iki kenarı: her nokta için sol ve sağ köşe.
pub fn strip(points: &[Point], half: f32, closed: bool, out: &mut Vec<[Point; 2]>) {
    out.clear();
    let count = points.len();
    let way = |a: Point, b: Point| -> Option<Point> {
        let (x, y) = (b[0] - a[0], b[1] - a[1]);
        let size = x.hypot(y);
        (size > 1e-4).then_some([x / size, y / size])
    };
    for i in 0..count {
        let before = if i > 0 {
            way(points[i - 1], points[i])
        } else if closed {
            way(points[count - 1], points[0])
        } else {
            None
        };
        let after = if i + 1 < count {
            way(points[i], points[i + 1])
        } else if closed {
            way(points[i], points[0])
        } else {
            None
        };
        let (a, b) = match (before, after) {
            (Some(a), Some(b)) => (a, b),
            (Some(a), None) | (None, Some(a)) => (a, a),
            (None, None) => ([1.0, 0.0], [1.0, 0.0]),
        };
        let mut side = [-(a[1] + b[1]), a[0] + b[0]];
        let size = side[0].hypot(side[1]);
        if size < 1e-3 {
            side = [-a[1], a[0]];
        } else {
            side = [side[0] / size, side[1] / size];
        }
        // köşe payı: keskin dönüşte çizgi sivrilip uzamasın
        let reach = half / (side[0] * -a[1] + side[1] * a[0]).max(0.4);
        let p = points[i];
        out.push([
            [p[0] - side[0] * reach, p[1] - side[1] * reach],
            [p[0] + side[0] * reach, p[1] + side[1] * reach],
        ]);
    }
}
