# FOCUS LOCK — UI Guidelines

Design Direction: **Precision Minimalism — Dark First**

## 1. Brand & Aesthetic Principles

- **Primary Tagline**: "Your time. Your rules. Zero distractions."
- **Brand Statement**: "OWN YOUR ATTENTION. LOCK THE DISTRACTIONS."
- **Visual Hierarchy**: Deep charcoal-black canvas, crisp off-white typography, minimal elevated surfaces, thin subtle hairline dividers, compact mobile proportions, and restrained lime-green accents reserved exclusively for meaningful primary actions, active states, and progress indicators.
- **Anti-Patterns (Strictly Forbidden)**:
  - Purple or blue gradient backgrounds
  - Random decorative circles or blobs
  - Excessive glassmorphism or heavy drop shadows
  - Unnecessary illustrations or decorative mascots
  - Repeated identical marketing cards
  - Oversized colourful badges or sliders
  - Fake charts or fabricated analytics
  - Gratuitous continuous animations

## 2. Exact Colour Tokens

| Token | Hex | Usage |
| :--- | :--- | :--- |
| `Background` | `#101211` | Primary screen canvas |
| `SecondarySurface` | `#181D19` | Cards, list containers, bottom sheets, nav bar |
| `ElevatedSurface` | `#252C26` | Interactive controls, chips, pressed states, selected tiles |
| `PrimaryAccent` | `#B9F36B` | Primary CTAs, active tabs, active progress bars, active focus indicators |
| `PrimaryText` | `#F3F5EF` | Headlines, primary labels, numerical readouts |
| `SecondaryText` | `#A5ADA4` | Metadata, subtitles, secondary descriptions, timestamps |
| `Warning` | `#E6A84A` | Approaching limit (>=80%), delayed monitoring, unconfirmed restriction |
| `Error` | `#E36D70` | Exhausted limit, revoked permission, failed restriction, destructive actions |
| `Divider` | `#242B25` | 1dp hairline separators and card borders |

## 3. Typography Scale

- **Display / UI Font**: Sans-serif geometric/clean grotesque (`FontFamily.SansSerif` / Inter-like clean metrics; Geist/Satoshi bundled when licensed assets are provided).
- **Numerical Timer Font**: Monospace (`FontFamily.Monospace` / Geist Mono equivalent with tabular figures `fontFeatureSettings = "tnum"`).

| Role | Size | Line Height | Weight |
| :--- | :--- | :--- | :--- |
| `LargeTimer` | `56sp` (range `48–64sp`) | `64sp` | Bold (`700`), tabular nums |
| `Display` | `32sp` | `38sp` | Bold (`700`) |
| `ScreenTitle` | `26sp` | `32sp` | SemiBold (`600`) |
| `SectionTitle` | `18sp` | `24sp` | SemiBold (`600`) |
| `BodyLarge` | `16sp` | `22sp` | Normal (`400`) / Medium (`500`) |
| `Body` | `14sp` | `20sp` | Normal (`400`) |
| `Metadata` | `12sp` | `16sp` | Medium (`500`) |

## 4. Layout & Spacing Tokens

- `SpaceBase`: `4.dp`
- `SpaceCompact`: `8.dp`
- `SpaceStandard`: `16.dp`
- `SpaceSection`: `24.dp`
- `SpaceLarge`: `32.dp`
- `ScreenHorizontalPadding`: `20.dp`
- `ButtonHeight`: `52.dp` (minimum touch target `>= 48.dp`)
- `InputHeight`: `52.dp`
- `RadiusSmall`: `8.dp`
- `RadiusStandard`: `14.dp`
- `RadiusLarge`: `20.dp`

## 5. Motion & Accessibility

- Screen transitions: `200ms` (`180–250ms` tween, fast-out-slow-in).
- Button press feedback: `120ms` (`100–150ms`).
- Respect system reduced-motion preferences (`Settings.Global.ANIMATOR_DURATION_SCALE == 0f` on Android; `UIAccessibility.isReduceMotionEnabled` on iOS) by collapsing transitions to `0ms` or instant crossfades.
- Minimum interactive touch target: `48dp × 48dp`.
- Dynamic font scaling: Never hardcode container heights around text; allow wrapping and vertical expansion up to `2.0x` font scale without clipping or horizontal overflow.
- Screen reader semantics: Every progress indicator, icon button, app row, chart bar, and restriction state banner must provide explicit `contentDescription` / `semantics` descriptions.
