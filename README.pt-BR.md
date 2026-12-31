[English](README.md) · **Português**

![Deadly Loudmouth Dice](docs/store/images/pt-BR/feature-graphic.png)

# Deadly Loudmouth Dice

Um dado de seis faces para celular Android e relógio Wear OS. Ele lacra um segredo antes de você rolar e deixa conferir depois, no próprio app ou com qualquer ferramenta de SHA-256.

> Ainda não está no Google Play. Por enquanto, compile a partir do código.

| | Lacrado | Rolado | Verificado |
|---|---|---|---|
| **Celular** | <img src="docs/store/images/pt-BR/phone-1-seal.png" width="200" alt="Celular: o lacre aparece antes da rolagem"> | <img src="docs/store/images/pt-BR/phone-2-result.png" width="200" alt="Celular: o resultado e o veredito"> | <img src="docs/store/images/pt-BR/phone-3-details.png" width="200" alt="Celular: os valores da rolagem"> |
| **Relógio** | <img src="docs/store/images/pt-BR/wear-1-seal.png" width="200" alt="Relógio: segredo lacrado antes da rolagem"> | <img src="docs/store/images/pt-BR/wear-2-result.png" width="200" alt="Relógio: o resultado"> | <img src="docs/store/images/pt-BR/wear-3-verify.png" width="200" alt="Relógio: o veredito"> |

- Funciona offline. O app não tem permissão de internet, anúncios, conta nem estatísticas.
- Celular e relógio funcionam sozinhos. Pareados, um pode mostrar as rolagens do outro; quem leva os dados é o Google Play services. Veja a [política de privacidade](PRIVACY.md).
- Em português e inglês, com suporte ao TalkBack.

## Como funciona

1. **Lacre.** O app sorteia um segredo, o `serverSeed`, e mostra o SHA-256 dele.
2. **Rolagem.** Você toca ou agita. O app cria um `clientSeed` com o gerador aleatório seguro do sistema misturado ao movimento, e usa o próximo número de rolagem, o `nonce`.
3. **Face.** `SHA-256(serverSeed + clientSeed + nonce)`; os 8 primeiros caracteres hexadecimais, módulo 6, mais 1.
4. **Revelação.** Os três valores aparecem, e Verificar refaz a conta.

## Confira uma rolagem você mesmo

Anote o lacre antes de rolar. Depois, com os valores mostrados após a rolagem:

```bash
serverSeed=2c5f6d3108c370a0cb06ad155b8f227a010f806d669325756dcf814f69a92194
clientSeed=f41f75dabe55b91765e43da7ebcf2a82af4ab8d2afb344f3d7cd3f08682075bb
nonce=42

printf '%s' "$serverSeed" | sha256sum                        # tem de ser o lacre
hash=$(printf '%s' "$serverSeed$clientSeed$nonce" | sha256sum | cut -c1-64)
echo "$hash"                                                 # o hash do resultado
echo $(( 0x${hash:0:8} % 6 + 1 ))                            # a face: 3
```

O formato exato dos bytes, oito vetores de teste e o tamanho do viés do módulo (menos de um em um bilhão) estão em [docs/GOLDEN_VECTORS.md](docs/GOLDEN_VECTORS.md), em inglês.

## O que a conferência prova

Ela prova que:

- o segredo não mudou depois que o lacre foi mostrado;
- a face sai dos três valores revelados, por uma regra pública.

Ela **não** prova que o sorteio foi justo. O app cria tanto o `serverSeed` quanto o `clientSeed`, então uma cópia adulterada poderia sortear de novo até gostar da face, e todas as conferências ainda passariam. Contra isso, leia o código, compile você mesmo ou [compare o código de uma versão](docs/REPRODUCIBLE-BUILD.md). Não use este dado para decidir uma aposta com alguém se você não confia na cópia do app que a pessoa usa.

## Compilar

Você precisa do JDK 21 e do Android SDK, com `ANDROID_HOME` apontando para ele. Não precisa de chave de assinatura.

```bash
./gradlew testDebugUnitTest assembleDebug
```

| Módulo | O que é |
|---|---|
| [`core`](core) | conta do dado, armazenamento, sincronização, textos e os testes |
| [`app`](app) | o app do **relógio** (Wear OS 3 ou mais novo) |
| [`phone`](phone) | o app do celular (Android 11 ou mais novo) |

A sincronização usa `play-services-wearable`, uma biblioteca fechada do Google. Ela só conecta dois apps com o mesmo pacote e a mesma assinatura; para testar, assine os dois com uma só chave.

## Contribuir e segurança

Veja [CONTRIBUTING.md](CONTRIBUTING.md). Para uma vulnerabilidade ou uma falha na prova, veja [SECURITY.md](SECURITY.md). Os dois estão em inglês, mas você pode escrever em português.

## Licença

Código: [Apache License 2.0](LICENSE). Copyright 2026 Albert E. Souza.

O nome "Deadly Loudmouth Dice", o ícone e as imagens da loja não fazem parte dessa licença: todos os direitos reservados. Se você publicar uma versão modificada, use outro nome e outro ícone.

O app também usa bibliotecas AndroidX, Jetpack Compose e Kotlin (Apache 2.0) e a `play-services-wearable`, nos termos do Google.
