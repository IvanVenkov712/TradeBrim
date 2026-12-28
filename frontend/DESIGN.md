# TradeBrim — Frontend Design Guidelines

## Design direction

TradeBrim is a simulated trading and portfolio management platform. Its UI should feel like a professional working tool, not a marketing website or a decorative dashboard.

Combine three complementary styles:

- **Modern SaaS:** restrained visuals, consistent components, clean typography and intuitive navigation.
- **Modern fintech:** readable financial metrics, portfolio summaries and informative charts.
- **Trading terminal:** compact, information-rich tables and market charts on trading screens, without unnecessary clutter.

Use the existing TradeBrim branding and TB monogram. Keep the product visually distinct rather than copying an existing trading platform.

## Themes and color tokens

Support dark, light and system modes. Dark is the recommended initial theme. Persist the user's preference and apply it consistently across screens. Both themes must be fully usable.

| Semantic token | Light | Dark |
| --- | --- | --- |
| Background | `#F4F6F9` | `#0B1120` |
| Surface | `#FFFFFF` | `#131E30` |
| Border | `#DFE5EC` | `#253247` |
| Primary | `#087D72` | `#2CE5BE` |
| On primary | `#FFFFFF` | `#0B1120` |
| Text | `#111D31` | `#F1F5F9` |
| Muted text | `#64748B` | `#94A3B8` |
| Positive / success | `#15803D` | `#34D399` |
| Negative / error | `#DC2626` | `#F87171` |
| Warning / pending | `#B45309` | `#FBBF24` |
| Information | `#2563EB` | `#60A5FA` |

- Define these as centralized semantic design tokens (for example, CSS custom properties), rather than hardcoding colors in components.
- Use the teal accent selectively for primary actions, active navigation and focus states.
- Reserve semantic colors for meaningful financial information and application statuses. Do not rely on color alone to convey profit/loss, order status or errors; use signs, labels or icons as appropriate.
- Derive consistent hover, pressed, disabled and selected states from the theme. Verify text and control contrast in both themes.

## Branding

Use the light or dark SVG logo according to the active theme and the square TB icon for compact navigation and the favicon. Keep the original proportions and colors.

Store shared branding assets in `frontend/src/assets/branding/` and reference the same source assets from the repository README where practical. Place the favicon in `frontend/public/`.

## Typography

- **Inter:** default UI font, including headings, forms and tables.
- **Space Grotesk:** optional brand and prominent display headings.
- **JetBrains Mono:** technical identifiers, hashes and similar technical content; avoid making the entire interface monospaced.
- Use a compact but readable type scale. Create hierarchy through weight, size and spacing rather than decoration.
- Use `font-variant-numeric: tabular-nums` for financial values and other frequently changing numbers.
- Right-align comparable numeric table columns. Format currencies, quantities and timestamps consistently.

## Components and visual language

- Use moderate corner radii (typically 6–10 px), subtle borders and minimal shadows.
- Prefer Lucide icons with consistent stroke weight and sizing.
- Use a consistent spacing scale (a 4 px base is recommended).
- Keep buttons, inputs, tables, dialogs, tooltips and status indicators visually consistent.
- Make the primary action clear; distinguish destructive and secondary actions.
- Use short, purposeful transitions and respect reduced-motion preferences.
- Use visible keyboard focus indicators and accessible names for icon-only controls.

## Screen layout and information density

- Use a clear navigation structure, with a sidebar on desktop and an appropriate responsive alternative on narrow screens.
- Prioritize the task of each screen. Portfolio views should emphasize balances, positions and performance; trading views should emphasize market data, order entry and execution status.
- Use cards only to group related information. Prefer tables, lists and simple sections when they suit the content better.
- Make financial tables compact and scannable while preserving legibility.
- Use charts only when they convey meaningful data. Keep grids, axes, legends and tooltips unobtrusive but informative.
- Preserve clear loading, empty, error and disabled states. Never display fabricated financial data as a substitute for missing API fields.
- Check responsive layouts, long values, overflow and keyboard interaction.

## Anti-patterns

Avoid:

- Excessive gradients, neon effects, glassmorphism and decorative shadows.
- Oversized hero headings, marketing copy, unnecessary badges and filler text.
- Excessive whitespace, nested cards and generic dashboard layouts.
- Decorative charts, redundant headings and animations without a functional purpose.
- Inconsistent component styling, cramped layouts or interfaces that resemble outdated administrative software.
- Sacrificing usability, data accuracy or accessibility for visual polish.

The goal is a cohesive, credible and efficient interface designed for everyday use.
