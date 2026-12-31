# Play Store Listing — Deadly Loudmouth Dice

> Text and images for Google Play. Under the title and description headings there is only the text to paste.

## Title

Deadly Loudmouth Dice

## Short Description (EN)

A die for phone and Wear OS: secret sealed before the roll, checked after.

## Short Description (PT-BR)

Um dado para celular e Wear OS: segredo lacrado antes, conferido depois.

## Long Description (EN)

Deadly Loudmouth Dice is a six-sided die for your phone and your Wear OS watch.

SEALED BEFORE, VERIFIED AFTER
The app creates a secret number, the serverSeed, and lets you see its seal (the SHA-256 hash) before you roll. Shake the device or tap the die. The face comes from that secret, a clientSeed created when you roll and a roll counter. After the reveal you can see all of them, and Verify redoes the math on your device.

CHECK A ROLL OUTSIDE THE APP
With any SHA-256 tool:
1. The SHA-256 of the serverSeed must equal the hash shown before the roll.
2. The SHA-256 of serverSeed, clientSeed and nonce (the roll counter), joined with no separator, is the result hash.
3. Take the first 8 hex characters of the result hash as an integer, take it mod 6 and add 1: that is the face.
In a terminal, use printf instead of echo: an extra line break changes the hash.

OFFLINE
Each device works 100% offline: it rolls, reveals and verifies on its own. The app has no internet permission.

SYNC (OPTIONAL)
With phone and watch paired, Google Play services — not this app — carries the history between them: directly over Bluetooth, with standard Bluetooth encryption, or, when Bluetooth isn't available, through Google's servers with end-to-end encryption. Google may also keep a copy in the cloud, even with Bluetooth.
Sync is on by default. Once the other device has connected, you can turn it off at the top of History.

HISTORY
The last 100 rolls made on each device stay in its history and can be verified again.

Free of charge, without ads and without an account. In English and Portuguese (Brazil), with TalkBack support.

## Long Description (PT-BR)

Deadly Loudmouth Dice é um dado de seis faces para o seu celular e o seu relógio com Wear OS.

LACRADO ANTES, CONFERIDO DEPOIS
O app cria um número secreto, o serverSeed, e deixa você ver o lacre dele (o hash SHA-256) antes de rolar. Agite o aparelho ou toque no dado. A face vem desse segredo, de um clientSeed criado na hora da rolagem e de um contador de rolagens. Depois da revelação você vê todos eles, e Verificar refaz a conta no seu aparelho.

CONFIRA UMA ROLAGEM FORA DO APP
Com qualquer ferramenta SHA-256:
1. O SHA-256 do serverSeed precisa ser igual ao hash mostrado antes da rolagem.
2. O SHA-256 de serverSeed, clientSeed e nonce (o contador de rolagens), juntos e sem separador, é o hash do resultado.
3. Pegue os 8 primeiros caracteres hexadecimais do hash do resultado como um número inteiro, calcule o resto da divisão por 6 e some 1: essa é a face.
No terminal, use printf em vez de echo: uma quebra de linha a mais muda o hash.

OFFLINE
Cada aparelho funciona 100% offline: rola, revela e verifica sozinho. O app não tem permissão de internet.

SINCRONIZAÇÃO (OPCIONAL)
Com celular e relógio pareados, quem leva o histórico de um para o outro é o Google Play services, não o app: direto por Bluetooth, com a criptografia padrão do Bluetooth, ou, quando o Bluetooth não está disponível, pelos servidores do Google, com criptografia de ponta a ponta. O Google também pode guardar uma cópia na nuvem, mesmo com Bluetooth.
A sincronização vem ligada. Depois que o outro aparelho se conecta, dá para desligar no topo do Histórico.

HISTÓRICO
As últimas 100 rolagens feitas em cada aparelho ficam no histórico dele e podem ser verificadas de novo.

Grátis, sem anúncios e sem conta. Em português (Brasil) e inglês, com suporte ao TalkBack.

## Images

In `images/`: `en-US/`, `pt-BR/` and `icon-512.png`. The phone screens come from the signed 2.0.1 release build and the watch screens from the signed 2.0 build, whose screens are the same, on emulators, interface only. One system icon was painted out of the phone status bar. If the interface or the icon changes, take them again.

- Wear OS: 4 per language, 480x480 px, no frame and no added text.
- Phone: 5 per language, 1080x1920 px (9:16).
- Feature graphic: one per language, 1024x500, 24-bit PNG without alpha. The two lines of text are the real seal and result hash of the Help example; the first 8 characters of the lower one give the face 1.
- App icon: 512x512, 32-bit PNG, drawn from the app's own icon.

The screens show each device on its own. The sync card and rolls from the other device are not shown.

Google's rules: https://support.google.com/googleplay/android-developer/answer/9866151
