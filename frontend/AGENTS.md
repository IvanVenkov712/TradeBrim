# TradeBrim Frontend — Agent Instructions

## Product and UX

- Act as an experienced frontend engineer and product designer. Proactively apply established UX and accessibility practices without waiting for explicit instructions.
- Design around user workflows and mental models, not backend entities, DTOs, or database schemas. Keep the interface intuitive, efficient, and appropriate for a trading application.
- Present data with meaningful labels, readable statuses, consistent units, dates and monetary formatting. Preserve its accuracy, precision, and semantics.
- Never expose raw internal IDs, UUIDs, foreign keys, event IDs, idempotency keys, or enum constants in ordinary UI. Use meaningful names and references instead. Expose useful identifiers only in appropriate detail views, with a copy option when helpful.
- Provide clear loading, empty, pending, success, and error states. Translate technical errors into useful messages without hiding their meaning. Distinguish order submission, approval, execution, and portfolio settlement; do not imply completion prematurely.

## Visual Design

- Create a modern, polished, distinctive fintech interface with clear hierarchy, consistent typography, spacing, alignment, contrast, and appropriate information density.
- Avoid dated, rigid, bureaucratic layouts and generic AI-generated or SaaS-template aesthetics. Do not rely on component library defaults as a substitute for design.
- Prefer restrained, purposeful design. Avoid gratuitous gradients, glow, glassmorphism, excessive rounding, nested cards, badges, icons, repetitive headings, marketing copy, and explanatory filler.
- Make important information and actions easy to find. Keep visual patterns consistent and layouts responsive, accessible, and usable with realistic amounts of data.
- Review the rendered UI, not just its code. When browser access is available, inspect representative workflows and viewport sizes, identify visual and usability issues independently, and refine them before declaring the task complete.

## Frontend–Backend Contract

- Treat the frontend and backend as parts of one evolving product. Inspect existing API contracts and related endpoints before implementing a feature.
- If required data or behavior is missing or ambiguous, explain the gap and propose the appropriate API or backend change. Obtain approval before changing backend contracts or behavior.
- Never invent, hardcode, or substitute missing domain data, expose internal IDs as replacements for missing labels, or silently omit essential information. Do not represent unavailable data as zero, current, or confirmed.
- Avoid unnecessary requests, fragile client-side joins, duplicated business logic, and workarounds for inadequate API contracts. Keep unaffected work moving if a decision is pending.
- Respect the asynchronous nature of the system, backend validation and authorization, and idempotent order submission. Use the backend as the source of truth.

## Development Approach

- Prefer simple, maintainable solutions suited to the MVP. Do not introduce unnecessary dependencies, architectural complexity, or unrequested features.
- Follow existing project conventions and current official documentation. Raise consequential design or architectural decisions instead of making unsupported assumptions.
- Follow the visual identity, design tokens, and UI
guidelines defined in DESIGN.md.
- Do not add or modify tests unless explicitly requested.
- Install dependencies if needed instead of implementing everything from scratch.
