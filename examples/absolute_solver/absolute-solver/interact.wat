(module
  ;; Gift API 1.0
  (import "gift" "color"    (func $color (param i32) (result i32)))
  (import "gift" "param"    (func $param (param i32) (result f32)))
  (import "gift" "set"      (func $set (param i32 i32 f32)))
  (import "gift" "particle" (func $particle (param f32 f32 f32 i32)))
  (import "gift" "rect"     (func $rect (param f32 f32 f32 f32 i32)))
  (global $seed (mut i32) (i32.const 1337))
  (global $burst (mut i32) (i32.const 0))

  ;; pseudo random number 0 .. n-1
  (func $rnd (param $n i32) (result i32)
    (global.set $seed (i32.add (i32.mul (global.get $seed) (i32.const 1103515245)) (i32.const 12345)))
    (i32.rem_u (i32.shr_u (global.get $seed) (i32.const 16)) (local.get $n)))

  ;; a tap starts a short glitch burst
  (func (export "gift_event") (param i32 f32 f32)
    (global.set $burst (i32.const 20)))

  (func (export "gift_frame") (param $time i32) (result i32)
    (local $i i32) (local $count i32) (local $jump i32)
    ;; how many particles: 4 .. 36
    (local.set $count (i32.add (i32.const 4) (i32.trunc_f32_s (f32.mul (call $param (i32.const 0)) (f32.const 32)))))
    (if (global.get $burst)
      (then (global.set $burst (i32.sub (global.get $burst) (i32.const 1)))
            (local.set $jump (i32.sub (call $rnd (i32.const 61)) (i32.const 30)))))
    ;; shards (element 4) and eye (element 3) jitter horizontally (property 0 = x)
    (call $set (i32.const 4) (i32.const 0) (f32.convert_i32_s (local.get $jump)))
    (call $set (i32.const 3) (i32.const 0)
      (f32.convert_i32_s (i32.div_s (local.get $jump) (i32.const 3))))
    (block $done
      (loop $next
        (br_if $done (i32.ge_u (local.get $i) (local.get $count)))
        (call $particle
          (f32.convert_i32_u (call $rnd (i32.const 1000)))
          (f32.convert_i32_u (call $rnd (i32.const 1000)))
          (f32.convert_i32_u (i32.add (i32.const 2) (call $rnd (i32.const 6))))
          (call $color (i32.const 1)))
        (local.set $i (i32.add (local.get $i) (i32.const 1)))
        (br $next)))
    (if (local.get $jump)
      (then (call $rect (f32.const 100) (f32.convert_i32_u (call $rnd (i32.const 900)))
                        (f32.const 800) (f32.const 14) (call $color (i32.const 0)))))
    ;; next frame in 80 ms
    (i32.const 80)))
