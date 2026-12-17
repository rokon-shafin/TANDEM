# TANDEM design system (current implementation)

## Theme behavior

`src/main/resources/static/css/app.css` is the sole stylesheet and contains base styles, tokens, components, responsive rules, and theme overrides. Authenticated pages select the saved account theme from the server-rendered metadata before paint; login and registration use the local preference fallback. Supported modes currently include Light, Dark, Gradient, and System. Palette, background, reduced-motion, and compact-density preferences remain layered on top.

The primary Light tokens use a lavender accent (`#6d5ef0`), pale lavender-gray canvas (`#eef1f7`), white surfaces, and muted secondary text. Dark uses a near-black canvas (`#0e1016`), charcoal surfaces (`#151821`), pale text, and purple accent (`#7c6df0`). Semantic colors are exposed as tokens. `System` applies the dark token set when the OS requests dark mode.

The previous second stylesheet and Google Fonts import have been removed. Typography uses an Inter-first system font stack; a self-hosted Inter font asset is not currently present.

## Shared components

Existing pages reuse shared shell/navigation fragments, cards, buttons, badges, form controls, progress indicators, planner blocks, SVG sprite icons, confirmation dialog behavior, and responsive layout rules. Components are mostly class-based CSS applied to server-rendered Thymeleaf HTML. `page-enhancements.js` and module-specific local scripts progressively enhance interactions.

## Responsive behavior

The existing CSS contains historical breakpoints rather than the requested single 1280/1024/768/480 set. Desktop navigation collapses and becomes an overlay drawer at narrow widths. Full mobile bottom-tab navigation and 360px browser verification are not implemented/verified.

## Accessibility and security status

Pages include English language metadata, a skip link in the authenticated navigation, landmarks, SVG navigation icons, and focus-visible styling. JavaScript page behaviors are now external same-origin files, and inline event attributes have been removed. Dynamic Thymeleaf progress widths and planner event positioning still require a CSP-compatible rendering approach. CSP and contrast have not been browser-audited. Do not claim strict CSP readiness yet.

## Design references

The supplied references are now retained at `docs/design-reference/dark.png` and `docs/design-reference/light.png`. The first has a charcoal workspace, compact KPI cards, purple accent and charts; the second uses a light neutral canvas, white cards, thin lavender-blue top edges and a right-side insight rail. The main palette and Overview layout are being aligned to these patterns while replacing all business-specific content with actual productivity records. Browser screenshot comparison remains outstanding.
