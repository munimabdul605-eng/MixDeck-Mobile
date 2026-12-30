# MixDeck Mobile Design Specification

## Design Read
Reading this as: a native Android digital audio console and sample pad mixer for live streamers, content creators, and mobile audio operators, in a tactile dark hardware console style, dial `ENERGY 2 / RHYTHM 2 / MOTION 1`.

## Verified WCAG AA Palette
| Role | Token | Hex | Contrast Evidence |
|---|---|---|---|
| Console Ground | `ConsoleGround` | `#0D1014` | Primary text `#F0F4F8` = 17.25:1 (PASS AA) |
| Chassis Surface | `ChassisSurface` | `#151A21` | Primary text `#F0F4F8` = 15.81:1, Secondary `#9FB0C3` = 7.88:1 (PASS AA) |
| Strip Surface | `StripSurface` | `#1C232D` | Primary text `#F0F4F8` = 14.31:1, Secondary `#9FB0C3` = 7.13:1 (PASS AA) |
| Control Border | `ControlBorder` | `#6B7D92` | 4.14:1 on `#151A21`, 3.75:1 on `#1C232D` (PASS 3:1 non-text) |
| Muted Label | `TextMuted` | `#8B9DB2` | 6.87:1 on `#0D1014` (PASS AA) |
| Deliberate Accent | `AccentAmber` | `#F59E0B` | 8.88:1 on `#0D1014`, `#0D1014` text on Amber = 8.88:1 (PASS AA) |
| Meter Green | `MeterGreen` | `#22C55E` | `#0D1014` text = 8.37:1 (PASS AA) |
| Mute / Clip Red | `MuteRed` | `#C81E1E` | `#FFFFFF` text = 5.74:1 (PASS AA) |
| Solo Cyan | `SoloCyan` | `#38BDF8` | `#0D1014` text = 8.90:1 (PASS AA) |

## Sample Pad Presets (All >= 6.47:1 AA)
- Slate `#334155` (`#FFFFFF` text 10.35:1)
- Amber `#F59E0B` (`#0D1014` text 8.88:1)
- Teal `#2DD4BF` (`#0D1014` text 10.24:1)
- Crimson `#B91C1C` (`#FFFFFF` text 6.47:1)
- Royal `#1D4ED8` (`#FFFFFF` text 6.70:1)
- Lime `#84CC16` (`#0D1014` text 9.65:1)
- Plum `#7E22CE` (`#FFFFFF` text 6.98:1)
- Orange `#FB923C` (`#0D1014` text 8.42:1)

## Typography, Radii & Decisions (R-31)
- **Dark Console Ground (`#0D1014` / `#151A21`):** Live streaming and stage lighting require low-glare studio contrast so LED peak meters and pad states read clearly without eye strain (R-21).
- **One Deliberate Accent (`#F59E0B`):** Hardware amber marks active engine power, active dock tab, and selected controls without cluttering inactive channel strips.
- **Typography:** Android system sans (`FontFamily.SansSerif`) for fast native legibility plus `fontFeatureSettings = "tnum"` on all dB, Hz, ms, and sample rate readouts so numbers never jitter while meters move.
- **Radii (`4dp` meters/chips, `8dp` buttons/pads, `12dp` sheets/strips):** Crisp hardware-bezel radii differentiate interactive pads, channel strips, and bottom sheets without generic pill bloat (R-11).
- **Layout Rhythm (`RHYTHM 2`):** Persistent top console bar + bottom dock frame specialized views per job: vertical channel strips on Mixer, 4x4 grid on Sample Pads, 3-panel performance console on Easy Mode, and large stereo metering on Meter Suite.
- **Placeholder Brand Asset (R-23):** Launcher icon and top-bar mark use a clean dark slate `MD` monogram with an amber meter bar as an honest placeholder until final brand artwork is supplied.
