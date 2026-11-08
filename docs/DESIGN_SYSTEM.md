# DAYZERO design system (Phase 6)

Strictly black and white. Pure white `#FFFFFF` background, pure black `#000000` primary, `#777777` secondary text,
and R=G=B neutral greys for hairlines (`E9E9E9`), outlines (`CFCFCF`), fills (`F4F4F4`). No tints, accents or dark mode.
(Enforced by `DesignSystemTest.palette_isStrictlyBlackWhiteAndNeutralGrey`.)
Note: `#777777` on white is 4.48:1, marginally under WCAG AA for small text; it was mandated, so it is used only for secondary copy.

## Code map (`ui/theme`)
| File | Contents |
| --- | --- |
| `Theme.kt` | `Dz` colours, `DzSpace` spacing scale, `DzRadius` radii, type scale (size-specific tracking, tabular numerals), `LocalReduceMotion` |
| `Motion.kt` | `DzMotion`: ease-out `(0.23,1,0.32,1)`, ease-in-out `(0.77,0,0.175,1)`, drawer `(0.32,0.72,0,1)`; press 100 ms, fade 160 ms, state 200 ms, enter 240 ms, exit 140 ms; non-bouncing springs |
| `Buttons.kt` | `DzButton` (glossy black 3D primary / outlined secondary), `DzPill`, `DzTextAction`, `DzRoundButton` |
| `Surfaces.kt` | `dzGlass`, `dzCard`, `DzSheet`, `DzDialog` |
| `Controls.kt` | labels, metrics, headers, progress bar/ring, segmented control, list rows/groups, text field, switch colours, notice |

## The primary button
Layers: vertical black gradient → upper-half sheen → 1 px reflective top edge (fades both sides) → fine gradient border →
two-colour soft shadow. Press: scale 0.97 + 1.5 dp down + shadow 12→4 dp + sheen dims, one 0..1 value read only inside
`graphicsLayer`/draw lambdas (no recomposition per frame). Press 100 ms ease-out, release non-bouncing spring (interruptible).
Reduced motion: no scale/translation, only sheen/shadow change.

## Glass (honest scope)
Translucent white (0.95 for the nav bar), white top highlight, hairline border, light shadow, plus a white scroll-edge fade
behind the bar. **Compose has no backdrop-filter, so nothing behind the glass is blurred.** Used only on the bottom bar.
Sheets/dialogs are near-opaque white. Reduced-transparency is not a system setting on Android, so there is no special path.

## Motion decisions (animate / review-animations skills applied)
* Tab switches: 200 ms cross-fade, no movement (peers, switched often). Pushed pages: fade + 1/8-width slide, drawer curve, 280/220 ms. Reduced motion → fade only.
* Nav bar thumb and segmented-control thumb: spring, no bounce, interruptible. Bar hides on pushed pages (slide + fade, fast exit).
* Dialog: opacity + scale 0.96→1 (never from 0), 240 ms, centred origin (modal exempt).
* Task rows: `animateItem` placement spring when status changes move them between NOW / UPCOMING / COMPLETED; completion circle colour 200 ms.
* Progress ring 700 ms ease-out sweep; bars animate `scaleX` from the leading edge (transform only).
* Not animated: values that change often (counts), list scrolling, keyboard-driven input.
* Reduced motion = system `ANIMATOR_DURATION_SCALE == 0` (read once at theme creation).

## Screens
HOME (ring, three numbers, priorities), TASKS (summary, Add task, Now/Upcoming/Completed cards with one-tap complete + 3-way status),
SCREEN (today / limit / remaining, monitoring row, monitored apps with icon + progress), MONEY (spent / budget / remaining, today's
transactions, settings-style links), plus Settings (grouped, segmented currency / reminder options), Device Health (monochrome status marks),
Backup/Restore, History, App selection, Setup, Payment apps. Notifications keep their channels, actions and PendingIntents; titles lose emoji
and get a black accent colour.

## Verification
* `DesignSystemTest` (14 tests): palette, motion budget, button roles / enabled / reduced motion, pill, segmented, ring semantics, dialog, nav (4 tabs, selected state).
* `ScreenshotTest` renders the real content composables with fixture data to `app/build/ui-screenshots` (copies in `docs/screenshots`).
  **This is a Robolectric JVM render, not a device or emulator.** Shadows, blur and real font/OEM rendering are not faithful; no screenshots of
  dialogs/sheets could be captured (separate windows), so those are unverified visually.
