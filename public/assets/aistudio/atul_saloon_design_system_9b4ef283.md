---
name: "Atul Saloon Design System"
description: "Warm, tactile mobile-first grooming and salon booking design system with off-white canvas, crisp white cards, #EE8E2E orange accents, and high-contrast black circular actions."
---

## Overview

Atul Saloon is a friendly, trustworthy neighbourhood grooming and salon booking app built for fast mobile use. The interface pairs a warm off-white canvas with crisp white rounded cards so service prices, time slots, and booking statuses scan in a single glance. High-contrast black circular action buttons anchor primary taps, while vibrant `#EE8E2E` orange highlights active states, offers, and key booking moments.

## Colors

The palette centers on the brand orange `#EE8E2E` (`accent` / `primary-container`) for warmth and energy, paired with deep espresso-black (`action-dark` `#18181B`) for circular icon actions and crisp white (`surface-container-lowest` `#FFFFFF`) cards over a warm off-white canvas (`surface` `#FFF8F5`). Semantic status tokens distinguish Free, Pending, and Booked slots clearly.

```yaml
colors:
  accent: "#EE8E2E"
  on-accent: "#2E1500"
  action-dark: "#18181B"
  on-action-dark: "#FFFFFF"
  success: "#15803D"
  on-success: "#FFFFFF"
  success-container: "#DCFCE7"
  on-success-container: "#14532D"
  warning: "#B45309"
  on-warning: "#FFFFFF"
  warning-container: "#FEF3C7"
  on-warning-container: "#78350F"
  light:
    primary: "#8F4E00"
    on-primary: "#FFFFFF"
    primary-container: "#EE8E2E"
    on-primary-container: "#5C3000"
    secondary: "#80552F"
    on-secondary: "#FFFFFF"
    secondary-container: "#FDC395"
    on-secondary-container: "#784F2A"
    tertiary: "#006687"
    on-tertiary: "#FFFFFF"
    tertiary-container: "#00B2E9"
    on-tertiary-container: "#004056"
    error: "#BA1A1A"
    on-error: "#FFFFFF"
    error-container: "#FFDAD6"
    on-error-container: "#93000A"
    background: "#FFF8F5"
    on-background: "#221A13"
    surface: "#FFF8F5"
    surface-dim: "#E8D7CC"
    surface-bright: "#FFF8F5"
    surface-container-lowest: "#FFFFFF"
    surface-container-low: "#FFF1E8"
    surface-container: "#FCEBDF"
    surface-container-high: "#F6E5DA"
    surface-container-highest: "#F1DFD4"
    on-surface: "#221A13"
    surface-variant: "#F7DECC"
    on-surface-variant: "#544336"
    outline: "#877364"
    outline-variant: "#DAC2B0"
    inverse-surface: "#382E27"
    inverse-on-surface: "#FFEDE2"
    inverse-primary: "#FFB77B"
    shadow: "#000000"
    scrim: "#000000"
  dark:
    primary: "#FFB77B"
    on-primary: "#4C2700"
    primary-container: "#EE8E2E"
    on-primary-container: "#5C3000"
    secondary: "#F4BB8D"
    on-secondary: "#4A2806"
    secondary-container: "#67401C"
    on-secondary-container: "#E4AD80"
    tertiary: "#73D1FF"
    on-tertiary: "#003548"
    tertiary-container: "#00B2E9"
    on-tertiary-container: "#004056"
    error: "#FFB4AB"
    on-error: "#690005"
    error-container: "#93000A"
    on-error-container: "#FFDAD6"
    background: "#1A120B"
    on-background: "#F1DFD4"
    surface: "#1A120B"
    surface-dim: "#1A120B"
    surface-bright: "#42372F"
    surface-container-lowest: "#140D07"
    surface-container-low: "#221A13"
    surface-container: "#271E17"
    surface-container-high: "#322821"
    surface-container-highest: "#3D332B"
    on-surface: "#F1DFD4"
    surface-variant: "#544336"
    on-surface-variant: "#DAC2B0"
    outline: "#A28D7D"
    outline-variant: "#544336"
    inverse-surface: "#F1DFD4"
    inverse-on-surface: "#382E27"
    inverse-primary: "#8F4E00"
    shadow: "#000000"
    scrim: "#000000"
```

## Typography

**Mulish** brings friendly geometric warmth to headings and salon service titles, while **Instrument Sans** keeps booking times, slot labels, and form controls crisp on mobile screens. **Source Code Pro** is reserved for UPI transaction references (UTR) and booking IDs.

```yaml
typography:
  display-lg:
    fontFamily: "Mulish"
    fontSize: 36px
    fontWeight: 800
    lineHeight: 42px
    letterSpacing: -0.5px
  display-lg-mobile:
    fontFamily: "Mulish"
    fontSize: 28px
    fontWeight: 800
    lineHeight: 34px
    letterSpacing: -0.25px
  headline-lg:
    fontFamily: "Mulish"
    fontSize: 26px
    fontWeight: 700
    lineHeight: 32px
    letterSpacing: -0.25px
  headline-md:
    fontFamily: "Mulish"
    fontSize: 20px
    fontWeight: 700
    lineHeight: 26px
    letterSpacing: 0px
  title-lg:
    fontFamily: "Mulish"
    fontSize: 18px
    fontWeight: 700
    lineHeight: 24px
    letterSpacing: 0px
  title-md:
    fontFamily: "Instrument Sans"
    fontSize: 16px
    fontWeight: 600
    lineHeight: 22px
    letterSpacing: 0px
  body-lg:
    fontFamily: "Instrument Sans"
    fontSize: 15px
    fontWeight: 400
    lineHeight: 22px
    letterSpacing: 0px
  body-md:
    fontFamily: "Instrument Sans"
    fontSize: 14px
    fontWeight: 400
    lineHeight: 20px
    letterSpacing: 0px
  body-sm:
    fontFamily: "Instrument Sans"
    fontSize: 12px
    fontWeight: 400
    lineHeight: 16px
    letterSpacing: 0.1px
  label-lg:
    fontFamily: "Instrument Sans"
    fontSize: 14px
    fontWeight: 600
    lineHeight: 18px
    letterSpacing: 0.1px
  label-md:
    fontFamily: "Instrument Sans"
    fontSize: 12px
    fontWeight: 600
    lineHeight: 16px
    letterSpacing: 0.2px
  label-sm:
    fontFamily: "Instrument Sans"
    fontSize: 12px
    fontWeight: 600
    lineHeight: 14px
    letterSpacing: 0.25px
  mono-md:
    fontFamily: "Source Code Pro"
    fontSize: 13px
    fontWeight: 500
    lineHeight: 18px
    letterSpacing: 0px
```

## Layout & Spacing

Mobile-first single-column fluid grid (`390px` base) with `16px` horizontal page margins and `12px–16px` card gutters, expanding cleanly to a centered max-width container (`1200px`) for the desktop admin workspace. Bottom navigation sits fixed at the bottom on mobile with matching bottom clearance on `<main>`.

```yaml
spacing:
  gutter-xs: 4px
  gutter-sm: 8px
  gutter-md: 12px
  gutter-lg: 16px
  gutter-xl: 24px
  section: 24px
  page-margin: 16px
```

## Elevation & Depth

Cards sit as crisp white (`surface-container-lowest`) islands over the warm off-white canvas (`surface`), separated by tonal contrast and ultra-soft ambient shadows (`0 4px 16px rgba(34, 26, 19, 0.05)`) rather than heavy borders.

## Shapes

Generous, friendly rounded corners throughout: `20px` (`xl`) on service and booking cards, `16px` (`lg`) on inputs and slot tiles, `12px` (`md`) on chips and badges, and `9999px` (`full`) on black circular action buttons and pill CTAs.

```yaml
rounded:
  sm: 8px
  DEFAULT: 12px
  md: 12px
  lg: 16px
  xl: 20px
  2xl: 28px
  full: 9999px
```

## Motion & Micro-interaction

Transitions are snappy and tactile: button presses and slot selections respond in `120ms`, while bottom sheets and tab views glide smoothly in `220ms` with ease-out deceleration.

```yaml
motion:
  state-change:
    duration: 120ms
    delay: 0ms
    timingFunction: ease-out
  surface-enter:
    duration: 220ms
    delay: 0ms
    timingFunction: cubic-bezier(0.2, 0, 0, 1)
  surface-exit:
    duration: 150ms
    delay: 0ms
    timingFunction: cubic-bezier(0.3, 0, 1, 1)
```

## Voice & Content Strategy

Warm, direct, and practical—written like a neighbourhood salon owner welcoming regular clients. Use sentence case for headings and buttons, `₹` with no decimals for whole-rupee prices (`₹150`), and `Asia/Kolkata` 12-hour times (`10:30 AM`). Action labels name the outcome (`Book Slot`, `Confirm Booking`, `Pay with UPI App`).

## Components

Component implementations live as individual HTML sticker sheet files in
`components/`. Each file contains the canonical, styled HTML components with
`<!-- COMPONENT: name -->` comment markers. Read each file before use.

- **Badge** → `@components/badge.html` — `badge-numeric`, `badge-dot`
- **Button** → `@components/button.html` — `button-primary`, `button-icon`, `button-with-icon`
- **Card** → `@components/card.html` — `card-elevated`, `card-action`, `card-interactive`, `card-interactive-2`
- **Input Field** → `@components/input-field.html` — `input-field-text`, `input-field-icon`
- **Tabs** → `@components/tabs.html` — `tabs-horizontal`, `tabs-with-icon`
