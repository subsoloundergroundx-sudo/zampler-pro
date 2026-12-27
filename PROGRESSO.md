# PROGRESSO — Sampler Pro (zampler-pro)

Branch de trabalho: `fix/playhead-recomposition` (a partir de `main` @ 8e4868d).
Este arquivo registra o que já foi feito, o que foi validado no aparelho e o que falta.
Atualizar a cada commit.

## Estado dos commits

| Commit  | Descrição                                                        | Build APK | Validado no aparelho |
|---------|------------------------------------------------------------------|-----------|----------------------|
| 357ccf6 | Deadband do playhead no loop de telemetria                       | —         | não                  |
| d83833b | Workflow de APK (falhou no passo do SDK)                         | falhou    | —                    |
| 94ca469 | Workflow usa SDK pré-instalado                                   | passou    | —                    |
| fa8d593 | Playhead/peak como lambdas (lidos só em draw)                    | passou    | não (travou no teste inicial) |
| d7da80c | Pinça do piano roll com commit por frame                         | conferir  | não                  |
| f52f826 | Start do motor nas configurações em IO                           | conferir  | não                  |
| f8306b9 | EQ/OTT/Sidechain: tick lido só em draw                           | conferir  | não                  |
| 478e995 | `exciter_ms3.h` standalone (sem ligação ao motor)                | conferir  | —                    |

Nenhum commit foi mergeado no `main`. PR só após validação no aparelho.

## Diagnóstico de travada (baseline)

Medição antes das correções (Redmi Note 13, app em primeiro plano, com play):
- 1386 frames em 60 s (~23 fps), mediana 26 ms, p99 117 ms
- 144 "Slow UI thread", 175 "Slow issue draw commands", 2354 "High input latency"
- GPU folgada (mediana 11 ms)
- Trace: `animation` ~16 ms por frame; `Recomposer:recompose` ~842 ms em 40 chamadas

Ao medir: filtrar Perfetto pelo PID do app. Conferir `dumpsys activity activities | grep mResumedActivity` antes de confiar em framestats.

## Pendências

- [ ] Confirmar no GitHub Actions que 478e995 e os anteriores passaram
- [ ] Usuário instalar o APK mais recente e testar: pinça no piano roll, EQ/OTT/Sidechain, mixer e timeline com play, travada ao reabrir o app
- [ ] Captura de startup (travada ao reabrir) — exige aval do usuário
- [ ] Mixer e timeline: investigar recomposição na thread principal
- [ ] `SynfonexView`: `playheadTick` ainda lido na composição do root (MainActivity.kt ~2913)
- [ ] `PadInlineEditor`: playhead escrito a cada 16 ms e lido na composição do pad
- [ ] Identificar animação contínua que roda no play normal (`rememberInfiniteTransition` em PadGridComponents.kt só ativa em drag/edição)
- [ ] Sidechain/EQ: restam leituras de texto/cor na composição ("RES" do EQ, indicador do Sidechain)

## Exciter 3 bandas (em andamento)

Feito:
- [x] `exciter_ms3.h`: split 3 bandas com SVF TPT complementar (soma plana, erro 1.2e-7 com saturação desligada)
- [x] Saturação mid/side por banda, `tanh(d·x)/d` com mix
- [x] Testes no container: soma plana, ganho 0,994 em sinal baixo, sem NaN, 3º harmônico presente em sinal alto

Falta, nesta ordem (um commit por etapa, cada uma compilada antes da seguinte):
- [x] `dsp_modules.h`: novo enum e struct de pool (3b48c10)
- [ ] `engine.cpp/engine.h`: alocação, processamento no switch (~linha 5195), meters
- [ ] `jni_bridge.cpp`: getters/setters de parâmetros e meters
- [x] `MixerPluginCatalog.kt`: entrada EXCITER (id 21), 12 params, usa popup gen�rico por enquanto
- [ ] Roteamento no `MixerPluginPopup` e popup novo
- [ ] Ganho de compensação de saída (drive alto derruba o nível)
- [ ] Detecção automática de bandas (hoje crossovers fixos 200 Hz / 2 kHz)
- [ ] Popup mobile com FFT básico e controles por banda

Atenção: `ExampleUnitTest.kt` referencia o título "OTT Multiband". Enums com `when` exaustivo precisam do novo caso.

Pendências de decisão do usuário:
- Número padrão de bandas (3 ou 4)
- Se o exciter atua no sinal todo ou só nos agudos

## Regras de trabalho

- Não mexer no celular sem permissão; usar adb só com o app aberto e aval do usuário.
- Não prometer 60 fps. Medir, corrigir e informar o que foi e o que não foi resolvido.
- APK é debug, gerado pelo GitHub Actions (aba Actions). Se a assinatura mudar, desinstalar antes (apaga dados locais).
- Compose: não ler estado que muda a cada frame na composição quando o valor só é usado em draw.
- Line endings: git avisa LF→CRLF; conferir diffs com `--ignore-cr-at-eol`.

## Histórico de sessões

- Sessão atual: criado este arquivo. Estado do repositório conferido (branch limpa, 10 commits listados).

## Padr�o de fluidez (refer�ncia: TimelineView)

Regra para todas as telas com zoom, pan ou playhead:

1. Estado de viewport (zoom, pan, posi��o do playhead) fica num controlador fora do Compose, como o ViewportCameraController em core/ViewportCameraPipeline.kt. N�o usar mutableFloatStateOf para isso.
2. Gestos escrevem no controlador. Nunca escrevem em estado do Compose a cada evento.
3. Tamanhos que dependem do zoom s�o lidos por lambda na fase de layout (Modifier.layout ou helpers como zoomWidth/zoomHeight no PianoRollView) ou no draw. Nunca como Dp/Float calculado na composi��o.
4. Playhead e meters s�o lidos por lambda, s� dentro do draw.
5. Leitura do motor (JNI) em loop roda em AppDispatchers.Telemetry, e a thread principal s� recebe o valor pronto.

Telas a migrar (status):
- [x] TimelineView (refer�ncia)
- [~] PianoRollView: zoom via lambda em ea1fb5; falta validar no build e no aparelho; ainda h� leitura de zoom na barra ZX/ZY e no bloco de sele��o (linhas ~2066).
- [ ] SequencerView / grade de pattern na tela principal
- [ ] MixerView e MixerPanel
- [ ] PadInlineEditor (playhead j� est� em draw; falta zoom da forma de ondas)
- [ ] Plugins (EQ, OTT, Sidechain, Exciter)
