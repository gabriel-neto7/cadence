# Cadence

Habit app for Android that I use every day. Kotlin and Jetpack Compose, no server, no ads. The app itself is in Portuguese.

I decided what it does, tested it on my phone and asked for the fixes. The code was written with Claude Code. The story, with what I decided and what went wrong: https://portfolio.gabrielneto-prod.workers.dev/en/cadence/

## What it does
- Build or quit a habit: yes or no, a count, or a measure with a unit.
- Reminders with a button to check it off, home screen widgets, streaks and yearly numbers.
- Optional backup to the user's own Google Drive. The app only sees its own hidden folder.

## Talking to it through Claude
I can ask Claude, by voice, to add or edit a habit. A small program on my computer leaves the request in the app's hidden Google Drive folder. The app picks it up, checks it, applies it and tells me on the phone. This is off by default, and only my phone uses it.

**The program on my computer is not in this repository, on purpose.** Its folder keeps the access to my Google account and copies of my habits, so it never leaves my computer. The part that receives and checks the requests is here: `Pedidos.kt` and `Nuvem.kt`, with their limits in `Limites.kt`.

## Where things are
| File | What it is |
|---|---|
| `Dados.kt`, `Limites.kt` | Habits, backup format and the limits for anything that comes from outside |
| `Contas.kt` | Streaks, consistency and yearly numbers |
| `Nuvem.kt`, `Pedidos.kt` | Google Drive backup and requests |
| `Lembretes.kt`, `Widgets.kt` | Reminders and widgets |
| `Tela*.kt` | Screens |
| `app/src/test` | Tests, including attacks with broken or malicious files |
| `BUGS.md` | Every bug, the wrong and the right result, and the test that keeps it from coming back (in Portuguese) |
| `SEGURANCA.md` | Security rules and the record of every flaw found (in Portuguese) |

## Tests
`gradle testDebugUnitTest` (JDK 17 and Android SDK 36). To run them before every commit: `git config core.hooksPath .githooks`

## License
GPL-3.0-or-later. You can use, study and change it. If you share a changed version, share its code under the same license. See `LICENSE`.

Fonts: Bricolage Grotesque, Limelight, Newsreader, Josefin Sans and Source Serif 4, under the SIL Open Font License (`licencas/`).
