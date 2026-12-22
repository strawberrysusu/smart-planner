# Kokedama Companion App: Balance Bar & Economy Specification

## 1. Trilingual Core Terminology (Game-Like / Visual)

To prevent user-customized wellness goals from breaking the marketplace economy, the app separates **Daily Growth Energy** from **Marketplace Currency**.

| Role | Korean (KO) | English (EN) | Japanese (JA) | Function |
| :--- | :--- | :--- | :--- | :--- |
| **Growth Energy** | **새싹** (*Saessak*) | **Sprout** | **めばえ** (*Mebae*) | Non-spendable XP earned from the daily Balance Bar. Grows the kokedama (Kid $\rightarrow$ Student $\rightarrow$ Adult) and fulfills daily care/watering. |
| **Marketplace Currency** | **이슬** (*Iseul*) | **Dew** | **しずく** (*Shizuku*) | Spendable currency earned strictly via system-controlled milestones. Used in the marketplace for accessories and decorative tools. |

---

## 2. Balance Bar Numbering System

The daily Balance Bar measures a user's actual daily activity ($A$) against their customized personal target ($T$). While $T$ is customizable, the **maximum daily Sprout payout ($P_{\max} = 100$)** is fixed by the system.

### Balance Ratio Calculation
$$R = \frac{A}{T} \times 100\%$$

### Zone Thresholds & Sprout (`새싹`) Payouts

Both under-achieving (too little) and over-achieving (burnout/excess) trigger diminishing returns.

| Balance Zone | Ratio ($R$) | Visual State | Daily Sprout (`새싹`) Payout | Care / Watering Effect |
| :--- | :--- | :--- | :--- | :--- |
| **Optimal Balance** | $85\% \le R \le 115\%$ | Lush Green (Centered) | **$100$ Sprouts** ($100\%$) | Full daily hydration & vitality |
| **Slight Under / Over** | $65\% \le R < 85\%$ or $115\% < R \le 135\%$ | Soft Yellow (Drifting) | **$70$ Sprouts** ($70\%$) | Standard hydration |
| **Moderate Under / Over** | $40\% \le R < 65\%$ or $135\% < R \le 160\%$ | Warm Amber (Strained) | **$40$ Sprouts** ($40\%$) | Light hydration |
| **Extreme Under / Over** | $R < 40\%$ or $R > 160\%$ | Muted Grey / Red (Imbalanced) | **$10$ Sprouts** ($10\%$) | Minimal care (no harsh penalty, but minimal growth) |

### Kokedama Growth Stages (Cumulative Sprouts)

| Growth Stage | KO / EN / JA | Cumulative Sprouts (`새싹`) Required | Approximate Pacing (at $85\text{–}100$/day) | Stage Evolution Dew (`이슬`) Bonus |
| :--- | :--- | :--- | :--- | :--- |
| **Stage 1: Kid** | 아이 / Kid / こども | $0$ | Day 1 (Starting state) | — |
| **Stage 2: Student** | 학생 / Student / がくせい | $700$ | ~7–10 days | **$+50$ Dew** |
| **Stage 3: Adult** | 성인 / Adult / おとな | $2,100$ | ~21–30 days | **$+150$ Dew** |

---

## 3. Marketplace Currency (`이슬` / Dew / `しずく`)

Dew is retained exclusively as the **marketplace currency** for purchasing accessories and decorative tools. Because Dew is decoupled from the customizable daily slider, it is minted only through un-gameable milestones:

* **3-Day Balanced Streak:** $+15$ Dew
* **7-Day Weekly Consistency (5+ balanced days/week):** $+40$ Dew
* **Kokedama Stage Evolution:** $+50$ Dew (Student), $+150$ Dew (Adult)
* **Monthly Calendar Milestones:** $+100$ Dew (e.g., 20 balanced days in a calendar month)

---

## 4. Core Economy Safeguards (Procedures)

### Procedure 1: Fixed Reward Cap (보상 상한 고정)
*Decouple the user's personal target from the reward ceiling.*
1. **User Input:** Allow the user to customize their daily balance target ($T$) based on their lifestyle (e.g., tasks, hours, or habits).
2. **System Lock:** Hardcode the maximum daily reward ($100$ Sprouts) and the diminishing-returns curve ($100\% \rightarrow 70\% \rightarrow 40\% \rightarrow 10\%$) on the server/app level.
3. **Result:** Changing $T$ never inflates daily currency generation.

### Procedure 2: Change Lock-In & Cooldown (변경 락인 및 쿨다운)
*Prevent same-day, reactive slider manipulation.*
1. **Queue Edits:** When a user modifies their balance target ($T$), save the new value as `pending_target`.
2. **Next-Cycle Activation:** Apply `pending_target` at **00:00 the next day** (or every **Monday at 00:00** for weekly cycles)—never retroactively to the current day's bar.
3. **Cooldown Enforcement:** Lock the target-editing UI for **7 days** after a change takes effect, displaying the next available adjustment date.

### Procedure 3: Dual-Currency Separation (재화 이원화: 성장/돌봄 vs 꾸미기)
*Separate daily wellness care from marketplace cosmetics.*
1. **Daily Loop (`새싹` / Sprout):** Route all daily Balance Bar payouts into **Sprouts**. Use Sprouts strictly to drive kokedama growth and automatic daily watering/care.
2. **Marketplace Loop (`이슬` / Dew):** Restrict **Dew** generation strictly to system-verified milestones (streaks, weekly summaries, growth evolutions).
3. **Shop Enforcement:** Configure all marketplace accessories and decorative tools to accept **Dew only**, ensuring forgiving daily targets never compromise shop value.

### Procedure 4: Growth-Day & Stage Unlocking (성장 일수 해금)
*Prevent early marketplace depletion even if a user hoards Dew.*
1. **Dual-Condition Pricing:** Assign every mid- and high-tier marketplace item two requirements: a **Dew cost** and a **Progression Gate**.
2. **Gate Types:**
   * *Tier 1 (Basic Accessories):* Available at **Kid** stage (Day 1+).
   * *Tier 2 (Decorative Tools):* Requires **Student** stage OR **$10$ cumulative balanced days**.
   * *Tier 3 (Rare Cosmetics):* Requires **Adult** stage OR **$25$ cumulative balanced days**.
3. **Validation:** Keep locked items visible in the marketplace with a progress indicator (e.g., *"Unlocks at Student Stage — 450/700 Sprouts"*) to motivate long-term consistency.