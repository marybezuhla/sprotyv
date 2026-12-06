# Безпека · Security

**Українською**

**Як повідомити про вразливість.** Приватно, через GitHub: вкладка Security → «Report a vulnerability» у цьому репозиторії. Будь ласка, не пишіть про вразливість у звичайних Issues, поки її не виправлено.

**Строки.**
- Підтвердження, що звіт отримано, — протягом 3 днів.
- Критичну вразливість (доступ до зашифрованих даних, виконання чужого коду, підроблене оновлення) виправляю протягом 7 днів.
- Решту — у найближчому випуску.

**Що підтримується.** Лише остання версія з [Releases](https://github.com/marybezuhla/sprotyv/releases/latest). Виправлення виходять новою версією; старі не оновлюються.

**Мінімальна версія Android — 12** (API 31): лише з неї є те, на чому тримається захист «Мого»: надійне сховище ключів із прив'язкою до відбитка чи PIN, заборона знімків і показу в «недавніх» на захищених екранах, явно закриті для інших застосунків компоненти, точніший контроль сповіщень на заблокованому екрані. Старші версії здебільшого вже не отримують оновлень безпеки.

**Як перевірити, що APK справжній.** Сертифікат підпису має SHA-256 `D0:02:41:49:9C:D4:4D:08:59:C5:76:2A:0B:4C:C3:17:86:23:58:C8:DF:32:10:FC:3A:0E:94:73:E0:38:A1:AC`. Перевірка: `apksigner verify --print-certs sprotyv-<версія>.apk` (apksigner є в Android SDK Build Tools).

---

**In English**

**How to report a vulnerability.** Privately, through GitHub: the Security tab → Report a vulnerability in this repository. Please do not describe it in public Issues until it is fixed.

**Timelines.**
- Receipt is confirmed within 3 days.
- A critical vulnerability (access to encrypted data, running someone else's code, a forged update) is fixed within 7 days.
- Others in the next release.

**Supported versions.** Only the latest one in [Releases](https://github.com/marybezuhla/sprotyv/releases/latest). Fixes come as a new version; older ones are not updated.

**Minimum Android version: 12** (API 31). Only from there is there what the protection of My data relies on: a reliable keystore bound to fingerprint or PIN, blocking screenshots and the recent-apps picture on protected screens, components explicitly closed to other apps, finer control of lock-screen notifications. Older versions mostly no longer get security updates.

**How to check that an APK is genuine.** The signing certificate's SHA-256 is `D0:02:41:49:9C:D4:4D:08:59:C5:76:2A:0B:4C:C3:17:86:23:58:C8:DF:32:10:FC:3A:0E:94:73:E0:38:A1:AC`. Check: `apksigner verify --print-certs sprotyv-<version>.apk` (apksigner comes with the Android SDK Build Tools).
