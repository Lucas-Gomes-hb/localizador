# Localizador

> **Projeto Educacional — Apenas para Uso Não Comercial**
>
> Este projeto foi desenvolvido exclusivamente para fins de aprendizado e estudo. Não deve ser utilizado para nenhuma finalidade comercial, monetização ou lucro de qualquer tipo. Veja a seção [Licença e Termos de Uso](#licença-e-termos-de-uso) para mais detalhes.

---

Localizador é um aplicativo Android nativo para compartilhamento de localização em tempo real e chat criptografado entre dois usuários via SMS. Não depende de servidores externos — toda a comunicação acontece diretamente entre os dispositivos por SMS.

---

## Índice

- [Funcionalidades](#funcionalidades)
- [Telas](#telas)
- [Arquitetura](#arquitetura)
- [Criptografia](#criptografia)
- [Stack de Tecnologias](#stack-de-tecnologias)
- [Como Rodar](#como-rodar)
- [Configuração](#configuração)
- [Licença e Termos de Uso](#licença-e-termos-de-uso)

---

## Funcionalidades

**Compartilhamento de Localização em Tempo Real**
O app rastreia continuamente a posição do usuário via GPS (serviço em foreground com intervalo de 30 segundos) e exibe no mapa a última localização conhecida do parceiro. Marcadores personalizáveis com emoji e cor identificam cada usuário no mapa.

**Distância e Rotas**
Calcula e exibe a distância entre os dois usuários em tempo real (em km ou metros), com estimativas de tempo a pé e de carro. Um botão abre o Google Maps com a rota entre as duas localizações.

**Chat Criptografado via SMS**
As mensagens de texto e de localização são enviadas por SMS comum, mas com criptografia AES-256-GCM aplicada antes do envio. Nenhum servidor intermediário é necessário — a comunicação é ponto a ponto entre os dois dispositivos. O histórico de chat fica apenas em memória e é perdido ao fechar o app.

**Modo de Compartilhamento Automático**
Um toggle ativa o envio automático de localização em intervalos regulares, sem necessidade de envio manual.

**Notificações de Mensagens**
Ao receber um SMS criptografado do parceiro, o app exibe uma notificação de alta prioridade com o conteúdo da mensagem (texto ou coordenadas).

**Configurações Personalizáveis**
Cada usuário pode definir:
- Emoji e cor do seu próprio marcador no mapa
- Emoji e cor do marcador do parceiro
- Número de telefone próprio e do parceiro (usados para derivar a chave de criptografia)

---

## Telas

| Tela | Descrição |
|---|---|
| **Mapa** | Exibe o mapa com os marcadores dos dois usuários, distância, tempo estimado e botão para abrir rotas no Google Maps. Permite enviar a localização atual manualmente. |
| **Chat** | Histórico de mensagens com suporte a texto e localização. Mostra a última mensagem recebida em destaque e campo para envio de texto. |

---

## Arquitetura

```
app/src/main/java/com/localizador/app/
├── MainActivity.kt        # UI principal com Jetpack Compose (Mapa + Chat)
├── LocationService.kt     # Foreground Service para rastreamento contínuo de GPS
├── SmsReceiver.kt         # BroadcastReceiver para SMS recebidos
├── SmsCodec.kt            # Criptografia AES-256-GCM e compressão de mensagens
├── LocationState.kt       # Singleton de estado compartilhado (localização do parceiro)
├── ChatMessage.kt         # Data class para mensagens do chat
└── Theme.kt               # Material 3 color scheme
```

**Fluxo de envio de localização:**
```
Usuário toca "Enviar" → MainActivity coleta GPS atual
  → SmsCodec.encode(coordenadas) → AES-256-GCM → Base64
  → SmsManager.sendTextMessage(número do parceiro, mensagem cifrada)
```

**Fluxo de recebimento:**
```
SMS chega → SmsReceiver (BroadcastReceiver)
  → SmsCodec.decode(mensagem) → AES-256-GCM decrypt
  → LocationState atualizado (se for localização)
  → ChatMessage adicionado ao histórico
  → Notificação disparada
```

Não há gerenciamento de estado externo (sem ViewModel, Hilt ou Room). O estado da UI é gerenciado por `mutableStateOf` do Compose e um singleton (`LocationState`) para compartilhar a localização entre o `SmsReceiver` e a `MainActivity`.

---

## Criptografia

Todas as mensagens são cifradas antes de serem enviadas via SMS.

- **Algoritmo:** AES-256-GCM (Galois/Counter Mode — autenticado)
- **Derivação de chave:** SHA-256 aplicado sobre a concatenação dos dois números de telefone (`meuNumero + numeroDoPartner`). Isso garante que ambos os lados derivem a mesma chave sem troca explícita de segredos.
- **Fallback:** Se os números não estiverem configurados, uma chave interna padrão é usada.
- **Compressão:** As mensagens passam por um algoritmo de compressão antes da cifragem para reduzir o tamanho do SMS.
- **Formato legado:** O app reconhece e processa SMS não criptografados de versões anteriores.

> A segurança da criptografia depende da confidencialidade dos números de telefone. Se um terceiro conhecer ambos os números, pode derivar a mesma chave.

---

## Stack de Tecnologias

| Tecnologia | Versão | Finalidade |
|---|---|---|
| Kotlin | 1.9.21 | Linguagem principal |
| Jetpack Compose | BOM 2024.02.00 | Framework de UI declarativa |
| Material 3 | — | Design system |
| Google Maps SDK | 18.2.0 | Exibição de mapa |
| Maps Compose | 4.3.0 | Integração Compose + Google Maps |
| Fused Location API | 21.1.0 | Rastreamento de GPS |
| SmsManager | Android SDK | Envio de SMS |
| BroadcastReceiver | Android SDK | Recepção de SMS |
| Foreground Service | Android SDK | GPS em background |
| SharedPreferences | Android SDK | Persistência de configurações |
| AES-256-GCM | javax.crypto | Criptografia de mensagens |
| PBKDF2 / SHA-256 | java.security | Derivação de chave |

**SDK:** minSdk 24 (Android 7.0) · targetSdk 35 (Android 15)

---

## Como Rodar

**Pré-requisitos:**
- Android Studio (Hedgehog ou superior)
- Android SDK API 24+
- Java 17
- Google Play Services instalado no dispositivo/emulador

```bash
# Clonar o repositório
git clone git@github.com:Lucas-Gomes-hb/localizador.git
cd localizador

# Build debug
./gradlew assembleDebug

# Instalar no dispositivo conectado
./gradlew installDebug
```

Ou abra o projeto diretamente no Android Studio e rode com o botão **Run**.

**Permissões necessárias em tempo de execução:**
- Localização precisa (`ACCESS_FINE_LOCATION`)
- Envio de SMS (`SEND_SMS`)
- Recebimento de SMS (`RECEIVE_SMS`)
- Notificações (`POST_NOTIFICATIONS` — Android 13+)

---

## Configuração

Após instalar o app:

1. Abra as **Configurações** dentro do app.
2. Informe seu número de telefone e o número do parceiro.
3. Escolha emojis e cores para os marcadores.
4. Certifique-se de que o parceiro instalou o mesmo app e configurou os mesmos números (em ordem inversa).

> Os números são usados para derivar a chave de criptografia. Ambos os dispositivos precisam ter os mesmos dois números configurados para que as mensagens sejam decifradas corretamente.

---

## Licença e Termos de Uso

Este projeto é disponibilizado sob a licença **Creative Commons Atribuição-NãoComercial 4.0 Internacional (CC BY-NC 4.0)**.

**Você tem liberdade para:**
- Usar, estudar, copiar, modificar e distribuir este projeto e seu código-fonte.
- Criar trabalhos derivados.
- Compartilhá-lo livremente com outras pessoas.

**Sob as seguintes condições:**
- **Atribuição** — Você deve dar o crédito apropriado ao(s) autor(es) originais e incluir um link para este repositório.
- **NãoComercial** — Você **não pode** usar este projeto, seu código ou qualquer derivado para fins comerciais, monetização, lucro, serviços pagos ou qualquer atividade que gere receita.

Texto completo da licença: [creativecommons.org/licenses/by-nc/4.0/deed.pt](https://creativecommons.org/licenses/by-nc/4.0/deed.pt)

---

> **Este projeto existe exclusivamente para fins educacionais e de estudo.**
> Os autores não se responsabilizam pelo uso indevido do software por terceiros.
> **Este projeto não deve ser utilizado para fins comerciais ou para geração de receita de qualquer tipo.**
