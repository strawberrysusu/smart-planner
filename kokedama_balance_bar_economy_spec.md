# Kokedama Companion App: Balance Bar & Economy Specification (v2 — Simplified 1.5–2/5 Learning Curve)

## 1. Core Design Goal: Zero-Friction Clarity (1 Screen = 1 Concept)

To keep the learning curve in the **1.5–2/5** range for a cozy wellness app, anti-exploit safeguards are built directly into the UI geometry, preset floors, and timing—never exposed as complex rules or negative penalties.

* **No negative numbers anywhere:** Always show earned amounts (e.g., `+65`), never deductions (`100 - 35`).
* **No red warning states:** Use calm, warm amber/dusk tones for under- or over-shooting.
* **The 1-line test:** Every screen concept must be understandable in one short sentence without onboarding lectures.

---

## 2. Trilingual Two-Track System (Strictly 2 Resources)

Daily watering is **free and automatic** with any daily check-in animation (no currency required). Only **two** non-overlapping tracks exist, placed on separate screens so users never confuse them like competing coins.

| Track | Korean (KO) | English (EN) | Japanese (JA) | Screen Placement | Function |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **Growth Energy** | **새싹** (*Saessak*) | **Sprout** | **めばえ** (*Mebae*) | **Today & Kokedama Growth** | Non-spendable XP earned from the daily Balance Gauge. Grows the kokedama (Kid $\rightarrow$ Student $\rightarrow$ Adult). |
| **Marketplace Currency** | **이슬** (*Iseul*) | **Dew** | **しずく** (*Shizuku*) | **Milestones & Shop** | Spendable currency earned strictly via system-verified milestones. Used exclusively for accessories and decorative tools. |

---

## 3. Center-Zone Balance Gauge (Bidirectional, Softened Floors)

Instead of a linear 0–100% fill bar (which trains users to max it out), the Today screen uses a **center-zone gauge** (bubble level / glowing center band) measuring daily activity ($A$) against the active preset target ($T$).

$$R = \frac{A}{T} \times 100\%$$

### Zone Thresholds & Fixed Daily Sprout Payouts ($P_{\max} = 100$)

The **sweet spot** is wide ($85\%\text{–}115\%$) and the **overshoot floor** stays forgiving ($\ge 60\%$) so rest and gentle pacing feel encouraging rather than punitive.

| Balance Zone | Ratio ($R$) | Status Label (EN / KO / JA) | Visual Tone | Daily Sprout (`새싹`) Earned | Kokedama Reaction |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **Center Sweet Spot** | $85\% \le R \le 115\%$ | Balanced / 균형 / バランス | Lush Green (Glowing Center) | `+100` Sprouts | Happy, hydrated, thriving |
| **Slight Drift (Under/Over)** | $65\% \le R < 85\%$ or $115\% < R \le 135\%$ | Light / Overfull · 여유 / 과다 | Soft Warm Yellow | `+80` Sprouts | Calm, steady |
| **Overshoot Floor (Excess)** | $R > 135\%$ | Overfull · 과다 · やりすぎ | Warm Dusk Amber | `+60` Sprouts | Sleepy, seeking shade |
| **Gentle Under (Low)** | $R < 65\%$ | Rest / Low · 부족 · ゆっくり | Soft Muted Sage | `+40` Sprouts | Resting peacefully |

> **Free Daily Watering:** Logging *any* check-in triggers the free watering animation on the kokedama—no Dew is spent on survival or basic care.

---

## 4. Kokedama Growth Stages & Stage-Gate Unlocks

Marketplace items are gated by **character stage silhouettes** rather than arithmetic day-count requirements.

| Growth Stage | KO / EN / JA | Cumulative Sprouts (`새싹`) | Approx. Pacing | Evolution Dew (`이슬`) Bonus | Shop Access Unlocked |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **Stage 1: Kid** | 아이 / Kid / こども | `0` | Day 1 (Start) | — | Tier 1: Basic Accessories |
| **Stage 2: Student** | 학생 / Student / がくせい | `700` | ~7–10 days | `+50` Dew | Tier 2: Decorative Tools |
| **Stage 3: Adult** | 성인 / Adult / おとな | `2,100` | ~21–30 days | `+150` Dew | Tier 3: Rare Cosmetics |

---

## 5. Marketplace Currency (`이슬` / Dew / `しずく`) Milestones

Dew is never minted by the daily balance gauge itself—only through un-gameable milestones:

* **3-Day Balanced Streak:** `+15` Dew
* **Weekly Consistency (5+ balanced days):** `+40` Dew
* **Stage Evolution:** `+50` Dew (Student), `+150` Dew (Adult)
* **Monthly Calendar Milestone (20 balanced days):** `+100` Dew

---

## 6. Simplified Safeguard Procedures (Built Into UX)

### Procedure 1: Fixed Daily Cap (Invisible Math)
1. **User View:** Show only one clean reward badge on the gauge (`Max +100`).
2. **System Rule:** Hardcode the maximum payout ($100$ Sprouts) and zone table server-side. Users never see formulas or anti-farming language.

### Procedure 2: 3 Preset Pace Modes (Scheduled for Tomorrow / Next Week)
1. **Replace Open Sliders:** Offer three curated modes with built-in minimum floors so users cannot enter `1 task = balanced`.
   * **Light** (*가볍게 / ゆったり*): Recovery weeks or travel.
   * **Steady** (*꾸준히 / ふつう*): Default everyday balance.
   * **Full** (*충실히 / しっかり*): High-focus weeks.
2. **Remove Edit from Today's Bar:** Place mode selection exclusively inside the **Tomorrow / Next Week** planning card.
3. **Clear Active Date Tag:** Label every option directly on the button (`Starts tomorrow` or `Starts Mon`) so delayed activation feels natural, not broken.

### Procedure 3: Spatial Two-Track Separation
1. **Today & Growth Screen:** Displays *only* the Center-Zone Gauge, free watering animation, and **Sprout** (`새싹`).
2. **Milestones & Shop Screen:** Displays *only* **Dew** (`이슬`) and marketplace items.
3. **No Shared Wallet Bar:** Never place Sprout and Dew side-by-side in the same header.

### Procedure 4: Stage-Name Shop Gates
1. **Dual Condition:** Mid- and high-tier items require **Dew** + a **Kokedama Growth Stage**.
2. **Simple Labels:** Show locked items with clean stage silhouettes and short labels (e.g., *"Unlocks at Student stage"*), avoiding arithmetic countdowns.

---

## 7. Progressive Disclosure Rollout

* **Day 1:** Show only the **Center-Zone Gauge**, free watering, and **Sprout**.
* **First Milestone:** Reveal **Dew** when the user earns their first drop and unlock the Marketplace tour.
* **First Edit / Locked Item:** Surface `Starts tomorrow` only when opening the planner, and stage locks only when tapping a locked shop item.