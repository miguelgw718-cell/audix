# audix: voice terminal for Android 8+

## Install
1. Install `audix.apk` (allow "install unknown apps").
2. Grant microphone, display over other apps, files and accessibility. If accessibility is blocked: App info > ⋮ > Allow restricted settings.
3. Tap START TERMINAL.

**Without a `.audix_sc`, audix needs Google speech recognition, which lives in the Google App: you must install the Google App. With a `.audix_sc` you don't.**

Say "help" to list commands. Install extra files with "Open with" and pick "install …" or "update …" (command, language, speech recognizer, speech generator). They run with audix's access to screen, files and shell, so install only what you trust.

## New in 3.8
"buscar arquivos <word>", "buscar apps <word>", "renomear 2", "instalar 2" (from a list), then "instalar / atualizar / cancelar" on the installer pop-up, "teclado de voz" types into the focused field, "clicar em <text>" needs no labels or grid.

## Music
`Musica.audix` (built in): "tocar música", "pausar música", "próxima música", "música anterior", "tocar música <name>". It uses Android media keys, so the player does not need to be on screen.

## Commands (`.audix`, JavaScript)
The file name is the command id.
```js
var nome = "flashlight";        // required
var descricao = "what it does";
var prioridade = 50;            // lower runs first
function comando(texto) { voz.falar(texto); return true; } // false = pass to the next one
```
Optional: `documentacao` (array), `funcoes`, `abre`, `abrirArquivo(path)`, `aoResultado(output, ok)`.
APIs: `entrada`, `confirmar`, `resto`, `voz`, `tela`, `digitacao`, `arq`, `sistema`, `intent`, `memoria`, `repo`, `web`, `bluetooth`, `usar`, `comandos`, `exec_com`. Installed commands need the screen/system permission for those APIs.

A repository is an https folder (or GitHub repo) with `.audix` files and an optional `index.json`: `[{"nome":"x","arquivo":"x.audix"}]`.

## Languages (`.audixt`)
A ZIP containing:
- `manifest.json`: `{"idioma":"zh","nome":"中文","nomes":{"ajuda":"帮助"}}`
  - `idioma`: language code, as Android uses it (`fr`, `de`, `zh`). `pt`, `en`, `es` are built in.
  - `nome`: shown in the language selector. Write it in the language itself (中文, not "Chinese").
  - `nomes`: translated name of each built-in command, keyed by command id.
- `strings.xml`: same format as `res/values/strings.xml`. **The id is the `name` attribute and must be identical to the app's** (e.g. `<string name="t_app_info">…</string>`). Missing ids appear in English.
- `comandos/<id>.audix`: translated code of each built-in command. `<id>` is the original file name in `assets/comandos/`. Set `var nome` to the translated name.

"Open with" names follow the Android system language (pt, en, es).

## Speech recognizers (`.audix_sc`)
ZIP with `manifest.json` (`nome`, `versao`, `intervalo` in ms) and one dex per language (`pt.dex`, `fr.dex`, ..., `other.dex`). Each holds class `Speach_Recognition` (no package): `public void init()` and `public String frame(short[] pcm)` (16 kHz mono; all audio not yet read; returns `null` or the speech). It receives an empty array while audix is speaking or busy.

## Speech generators (`.audix_sg`)
ZIP with `pt.js`, `en.js`, ..., `other.js`. Each defines `falar(text, language)` and calls `Audix.fim()` when the sound ends. Network and audio are available.

## Build
See [COMPILAR.md](COMPILAR.md). Test commands with `node testes/testar.js`. Never commit your keystore or its password.
