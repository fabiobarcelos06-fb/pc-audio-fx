# Sonora — equalizador, compressor e limiter para todo o Android

App de processamento de áudio com o mesmo funcionamento do Wavelet e visual inspirado no Poweramp.

## Como gerar o APK (sem computador)

1. Envie esta pasta para um repositório do GitHub.
2. O GitHub Actions (`.github/workflows/build.yml`) compila sozinho a cada envio.
3. Baixe o APK em **Releases** (ou em **Actions → execução → Artifacts**) pelo celular e instale.

Todas as versões são assinadas com a mesma chave (`app/sonora-debug.keystore`), então dá para
atualizar por cima sem desinstalar.

## Primeiro uso

1. Abra o app e permita as notificações.
2. Em **Cores → Captura de áudio**, ative o **Acesso a notificações** (detecta qual app está tocando).
3. Para pegar YouTube, Instagram, Facebook, WhatsApp e outros que não avisam o sistema, libere uma vez a
   permissão do modo legado com o Shizuku (Depuração sem fio) ou o LADB:

   ```
   pm grant com.sonora.eq android.permission.DUMP
   ```

   Players como o Spotify funcionam mesmo sem esse passo.

## Como funciona (igual ao Wavelet)

| Parte | Como é feito |
|---|---|
| Motor | `DynamicsProcessing` do Android com prioridade máxima, preso à sessão de áudio de cada app |
| Equalizador | 10 bandas (31 Hz–16 kHz) interpoladas numa grade de 127 bandas do pré-EQ, somadas ao AutoEq e ao loudness |
| Limiter | ataque v+1 ms · release v+1 ms · ratio 1+(v·0,25)² · threshold −(v+1) dB · pós-ganho v·0,1−5 dB |
| Ajuste de graves | banda única do MBC · corte v·2+10 Hz · pós-ganho v·0,1−5 dB · tipos Natural, Transiente e Sustain |
| Atenuador | automático = −(maior ganho somado entre as bandas) ou manual v·0,1−10 dB |
| Balanço | ganho por canal v·0,1−10 dB |
| Reforço de graves, Espacial e Reverb | `BassBoost`, `Virtualizer` e `PresetReverb` do Android |
| Captura | broadcasts `OPEN/CLOSE_AUDIO_EFFECT_CONTROL_SESSION` + modo legado (lê `media.audio_policy` com a permissão DUMP) |
| Compressor | (extra, o Wavelet não tem) segundo `DynamicsProcessing` com MBC de banda única em todo o espectro |

## Perfis

- **Geral**: vale quando o dispositivo ou a fonte não têm configuração própria.
- **Por dispositivo**: o app detecta a saída (Bluetooth pelo nome, fone com fio, USB, alto-falante) e aplica
  a última configuração feita para ela.
- **Por fonte**: Spotify, YouTube, Redes sociais (Facebook, Instagram, WhatsApp) e Outros apps. Cada app tocando
  recebe a configuração da sua fonte.
- **Prioridade**: na tela Perfis você escolhe quem vale quando os dois têm configuração.
- Cada bloco (EQ, compressor, limiter, graves) tem presets próprios com nome. O botão de salvar no topo
  faz o **salve geral** (todos os parâmetros num perfil).
