# Changelog

## Unreleased

- **Losing `welcomewagon.signin` ends a player's browser sessions (K1165).** Before, it only stopped `/login`, and a session already made kept working, for up to 30 days, in WelcomeWagon and in every program that reads the session files. The permission is checked whenever the page uses a session, at the 30-second check, and when the player joins or leaves. A clear no deletes the session file and drops the cookie. If the server doesn't answer in time, the page refuses that visit but keeps the file, so a lag spike signs nobody out. Whitelist and bans are now also checked on every use of a session, not only every 30 seconds.
- Limit: the permission can only be read while the player is online, because WelcomeWagon uses no permission plugin's API. Taken away while a player is offline, it ends their sessions when they next join; until then the whitelist and bans decide, as before.
- Also note: a player who got a session from an invite but was never granted `welcomewagon.signin` now loses that session when they first join. Servers that follow the README grant it to the default group, so nothing changes there.
- Tested: 299 unit and HTTP tests, 11 of them new (held, taken away, offline then joining, a restart, a check that throws or gives no answer, no names or cookies in the log). Six bot checks with real LuckPerms added to `test/acceptance.mjs`, not yet run on any Paper version. Not tested: a live server, a real game client.

## 0.7.0

- **Your own colors and font** under `page.theme`, for light and dark, or always one of them (`mode: dark`). Every color pair the page uses is checked against WCAG AA first; if one fails, the whole theme is left out and the console names the pair. The theme is served as `/theme.css` after the page's own stylesheet, so the strict CSP stays as it is.
- New welcome view layout: a greeting, then boxed sections for joining, the first steps and the map. Phones get one column, and from 52rem wide the first steps and the map sit side by side. Sign-out is a quiet text button. Smaller text.
- New `page.banner` setting: a PNG or WebP in `plugins/WelcomeWagon/`, at most 512 KB, served at `/banner`. Empty means no banner. A bad one is left out with a console warning. With a banner, the page name stays as a hidden heading and the picture's alt text.
- The default `page.steps` lines are shorter.
- Tested: unit and HTTP tests (new ones for the banner settings, the `/banner` answer, heading order, the no-banner page and a lone box in the grid), the bot suite on Paper 26.1.2, and screenshots at 320, 390 and 1280 px in headless Chromium. Not tested: 26.2 and 26.3 bot runs, a real phone, a screen reader.

Older release notes are in `docs/releases/`.
