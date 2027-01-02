# Changelog

## Unreleased

- Shorter `/login` refusal when sign-in is off, now one chat line. Unit tests pass; the bot suite wasn't run and nothing was seen in a real game client.
- Shorter wording on the signed-in welcome page (join steps and map card), matching the brand design. Not seen in a browser.

## 0.8.0 (2026-12-20)

- **Losing `welcomewagon.signin` ends a player's browser sessions (K1165).** Before, it only stopped `/login`, and a session already made kept working, for up to 30 days, in WelcomeWagon and in every program that reads the session files. The permission is checked whenever the page uses a session, at the 30-second check, and when the player joins or leaves. A clear no deletes the session file and drops the cookie. If the server doesn't answer in time, the page refuses that visit but keeps the file, so a lag spike signs nobody out. Whitelist and bans are now also checked on every use of a session, not only every 30 seconds.
- **Offline players are checked through LuckPerms (K1222).** When LuckPerms is installed, WelcomeWagon asks its API whether a player who is offline still holds `welcomewagon.signin`, at every 30-second check and on every visit to the page. Taken away while the player is away, their sessions end within about 30 seconds, without them joining. A player nothing says about falls back to the permission's default, so operators still count as holding it. LuckPerms is optional and loads first when present.
- **Without LuckPerms, a visit from an offline player is refused** (and so is a map hand-off for them), and the console and `/welcomewagon status` say so. The session file is kept, so the player can come back once LuckPerms is installed or they join the server. Players who are online are still checked through Bukkit. There is no setting that lets a visit through without an answer. If LuckPerms is installed but doesn't answer, the visit is refused and the file kept; the whitelist and bans still end a session for certain.
- Also note: a player who got a session from an invite but was never granted `welcomewagon.signin` now loses that session when they first join. Servers that follow the README grant it to the default group, so nothing changes there.
- Tested: 308 unit and HTTP tests, 20 of them new since 0.7.0 (held, taken away, offline then joining, a restart, a check that throws or gives no answer, no names or cookies in the log, LuckPerms answering, failing, stale or missing). The bot test with real LuckPerms (`test/acceptance.mjs`, 57 checks, 11 for this) passed on throwaway Paper 26.1.2, 26.2 and 26.3 servers, including an offline player losing the session without joining, and a visit refused at once. Not tested: LuckPerms missing on a real server (only in unit tests), a live server, a real game client.

## 0.7.0

- **Your own colors and font** under `page.theme`, for light and dark, or always one of them (`mode: dark`). Every color pair the page uses is checked against WCAG AA first; if one fails, the whole theme is left out and the console names the pair. The theme is served as `/theme.css` after the page's own stylesheet, so the strict CSP stays as it is.
- New welcome view layout: a greeting, then boxed sections for joining, the first steps and the map. Phones get one column, and from 52rem wide the first steps and the map sit side by side. Sign-out is a quiet text button. Smaller text.
- New `page.banner` setting: a PNG or WebP in `plugins/WelcomeWagon/`, at most 512 KB, served at `/banner`. Empty means no banner. A bad one is left out with a console warning. With a banner, the page name stays as a hidden heading and the picture's alt text.
- The default `page.steps` lines are shorter.
- Tested: unit and HTTP tests (new ones for the banner settings, the `/banner` answer, heading order, the no-banner page and a lone box in the grid), the bot suite on Paper 26.1.2, and screenshots at 320, 390 and 1280 px in headless Chromium. Not tested: 26.2 and 26.3 bot runs, a real phone, a screen reader.

Older release notes are in `docs/releases/`.
