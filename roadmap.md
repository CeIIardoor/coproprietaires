# 🗺️ Roadmap — Copropriétaires

> Follow-up ideas, ranked by value.
> None of them is started yet.
> Effort: **S** = small · **M** = medium · **L** = large

---

## ⚡ Start here — top 3

- 🥇 **Automatic reminders** — brings in money faster
- 🥈 **Owner self-service space** — fewer calls, fewer disputes
- 🥉 **Real documents** — today they are a mockup

---

## 📊 Ranked ideas

### 1. ⏰ Automatic payment reminders — `M`

- **Today:** the syndic sends each reminder by hand, one line at a time.
- **Do:** send reminders before and after the due date.
- **Reuse:** email and SMS sending + send log already exist.
- **Stop rule:** stop reminders when the owner pays.
- **Why:** saves time and brings in money faster.

### 2. 👤 Owner self-service space — `M`

- **Today:** owners see only 4 dashboard numbers.
- **Today:** finances are for the syndic only.
- **Do:** let owners see their lots, calls for funds, payments and balance.
- **Do:** let owners upload proof of a bank transfer and download a receipt.
- **Why:** removes many phone calls and disputes.
- **Why:** helps owners pay on time.

### 3. 📄 Real documents — `M`

- **Today:** the Documents page is a mockup.
- **Today:** the download button only shows a "simulated" message.
- **Do:** upload and download real files (meeting minutes, rules, contracts, quotes).
- **Reuse:** local storage + upload limit already exist.
- **Why:** documents are central to condo life.

### 4. 💰 Budget and expenses management — `M`

- **Today:** database tables exist for budgets, budget lines and expenses.
- **Today:** no API and no screen use them.
- **Do:** enter a budget, record an expense, compare planned vs real.
- **Why:** needed for transparent accounts and for the yearly meeting.

### 5. 🔐 Account security — `S to M`

- **Today:** users cannot change their password.
- **Today:** the syndic cannot reset a password or deactivate an account.
- **Do:** add password change, password reset, deactivate user.
- **Why:** needed before real users and real data.

### 6. 🔔 Ticket notifications and comments — `S to M`

- **Today:** tickets change status and owner, but nobody gets an email.
- **Today:** no comment thread — only photos and status history.
- **Do:** send alerts to syndic, prestataire and owner.
- **Do:** add comments on a ticket.
- **Why:** faster repairs and fewer follow-up calls.

### 7. 🧾 Statements and exports — `M`

- **Today:** data exists only on screen.
- **Do:** PDF call for funds, owner account statement, payment receipt.
- **Why:** owners and meetings need paper or PDF proof.
- **Why:** often required by Moroccan condo rules.

### 8. 💾 Backup, restore and audit log — `S to M`

- **Today:** no database backup plan.
- **Today:** the disk guard deletes old photos when the disk is full.
- **Do:** regular backups + a restore path.
- **Do:** audit log — who changed what (payments, status, users).
- **Why:** protects against data loss and helps resolve disputes.

### 9. 🏛️ General assembly module — `L`

- **Do:** convocations, agenda, resolutions, votes, minutes.
- **Why:** high value for the syndic — it is a recurring legal duty.
- **Size:** large feature.
- **Start small:** convocation + resolution records first, online votes later.

---

## 🚀 Bigger bet (after the list)

- 💳 **Online payment** — card or bank transfer via a Moroccan payment provider.
- **Can:** raise collection even further.
- **Needs:** a provider, fees and a contract.

---

## ✅ Notes

- Rank = value × ease. High value and low effort go first.
- All ideas reuse what the app already has: email, SMS, storage, upload cap, roles.
- Pick one, then plan it.
