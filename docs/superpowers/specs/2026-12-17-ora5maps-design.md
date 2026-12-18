# Ora5Maps — Design

Data: 2026-12-17
Status: aguardando aprovação do dono

## 1. Intenção

App Android de **uso pessoal** (APK instalado direto, sem loja) para o dono de um
**GWM Ora 5** (versões **BEV58** e **BEV45**). Faz quatro coisas:

1. Mostra os eletropostos no mapa, com foco no Brasil.
2. Prevê o consumo real do carro, partindo da autonomia do Inmetro e ajustando pelas
   condições da viagem.
3. Planeja viagens com paradas de recarga: carga prevista em cada chegada, tempo de
   recarga, tempo total, consumo e custo.
4. No **Android Auto**, mostra os postos e um painel do plano de viagem, enquanto o
   **Google Maps** desenha o trajeto e navega.

Leitura nossa do porquê (não dita pelo dono): a autonomia da etiqueta não bate com a
estrada, e o motorista quer saber, antes e durante a viagem, onde vai recarregar e
com quanto vai chegar.

## 2. Objetivos

- Mapa de eletropostos do Brasil, com filtro por conector, potência e tipo (AC/DC).
- Carro já cadastrado: Ora 5 BEV58 e BEV45, com os dados do Inmetro e da GWM.
  Parâmetros editáveis.
- Modelo de consumo que considera velocidade, subidas e descidas, temperatura e
  ar-condicionado, vento, chuva, passageiros e carga.
- Planejador de viagem (origem → destino) com paradas de recarga escolhidas
  automaticamente e trocáveis à mão.
- Envio da navegação ao Google Maps, trecho a trecho (até a próxima parada).
- Tela no Android Auto (app de categoria "recarga") com postos e painel da viagem.
- Calibração pessoal: depois de cada viagem, o dono informa o consumo real e o app
  ajusta as próximas previsões.

## 3. Não-objetivos (agora)

- CarPlay / iPhone (exige Mac, Xcode, conta Apple paga e autorização da Apple).
- Publicar na Play Store.
- Navegação curva a curva própria (é o "caminho 2", possível numa fase futura).
- Disponibilidade em tempo real dos postos, pagamento ou reserva de carregador.
- Login, contas, servidor próprio. Tudo fica no celular.
- Catálogo completo do Inmetro com todos os carros. Os dados ficam numa tabela que
  aceita outros modelos depois, mas só os dois Ora 5 entram agora.
- Ler a carga do carro direto (OBD, app My GWM). A carga é informada pelo dono.
- Viagem com vários destinos intermediários e ida-e-volta num plano só.

## 4. Anti-objetivos (seria fracasso mesmo funcionando)

- **Previsão otimista que deixa o carro sem carga.** Na dúvida, o app erra para o lado
  conservador e sempre respeita a reserva mínima.
- **Distrair o motorista.** A tela do carro usa só os modelos de tela do Android Auto;
  nada de digitar com o carro andando.
- **Custo recorrente.** Só serviços gratuitos (com chave pessoal quando exigida).

## 5. Restrições

- **Plataforma:** Android nativo. O Android Auto não aceita app web/WebView; exige app
  nativo com a Car App Library (`androidx.car.app`).
- **Instalação fora da loja:** o Android Auto só mostra o app depois de ligar
  "Fontes desconhecidas" nas opções de desenvolvedor do app Android Auto. O README
  explica o passo a passo.
- **Carro:** central de 14,6" com Android Auto sem fio.
- **Celular:** provavelmente um Galaxy Z Fold 8 (pelo outro repositório do dono). O
  layout precisa funcionar fechado e aberto.
- **Build:** pelo GitHub Actions, gerando APK como artefato, igual ao repositório
  Zfold8Wallpapers. Não há Android Studio local.
- **Repositório público:** chaves de API **não** podem ir dentro do APK nem do código.
- **Idioma:** interface em português do Brasil, unidades métricas, preços em R$.

## 6. Caminhos considerados

| Caminho | Como fica no carro | Prós | Contras |
|---|---|---|---|
| **1. Google Maps + painel do app (escolhido)** | Maps navega com trânsito real; o Ora5Maps (categoria recarga) mostra postos e painel da viagem. Alterna com um toque. | Trânsito real e voz do Maps; esforço menor. | Trajeto e painel em telas diferentes. |
| 2. GPS próprio | O Ora5Maps desenha mapa, rota, postos e painel juntos, com voz. | Tudo numa tela. | Sem trânsito real nem alertas; 3–4× mais trabalho. |
| Descartado: app web no APK | — | Reaproveita o modelo do app de wallpapers. | Não aparece no Android Auto. |
| Descartado: Waze como navegador | — | Popular. | Não aceita várias paradas vindas de outro app. |

Escolha do dono: **caminho 1**. O caminho 2 fica como fase futura, se fizer falta.

## 7. Dados

### 7.1 Carro (valores iniciais, todos editáveis)

| Campo | BEV58 | BEV45 | Origem |
|---|---|---|---|
| Bateria (nominal) | 58,3 kWh LFP | 45,3 kWh | GWM / imprensa |
| Autonomia Inmetro | 349 km | 293 km | Inmetro (via GWM/imprensa) |
| Autonomia WLTP | 435 km | 345 km | GWM |
| Consumo base (bateria ÷ Inmetro) | 16,7 kWh/100 km | 15,5 kWh/100 km | calculado |
| Recarga DC pico | 120 kW | 120 kW | GWM; BEV45 igual ao BEV58 segundo o dono |
| Recarga AC (carregador de bordo) | 6,6 kW | 6,6 kW | fontes divergem (6,6 ou 11); conservador |
| Conectores | CCS2 (DC) + Tipo 2 (AC) | idem | padrão Brasil; a confirmar no manual |
| Massa em ordem de marcha | ~1.650 kg | ~1.550 kg | estimativa, a calibrar |
| Cx × área frontal (CdA) | ~0,70 m² | ~0,70 m² | estimativa, a calibrar |

Outros campos do carro: **saúde da bateria** (% da capacidade original, padrão 100%),
**capacidade útil** (padrão = nominal × saúde), **fator pessoal de calibração**
(padrão 1,00).

Regra: com o fator pessoal em 1,00 e condições de referência (seção 8), o modelo
reproduz a autonomia do Inmetro.

### 7.2 Curva de recarga DC (estimativa inicial, editável)

Faixas de carga em kW, mesma tabela para as duas versões. A tabela reproduz o dado da
GWM: 30→80% do BEV58 em cerca de 20 min.

| Faixa de carga | Potência |
|---|---|
| 0–20% | 100 kW |
| 20–50% | 110 kW |
| 50–65% | 90 kW |
| 65–80% | 65 kW |
| 80–90% | 40 kW |
| 90–100% | 20 kW |

Potência real = menor valor entre a curva do carro e a potência do posto. Em AC:
menor valor entre o posto e o carregador de bordo. Somar ~5% de perda de recarga
para custo e kWh pagos.

### 7.3 Eletropostos

- **Fonte:** Open Charge Map (API v3, chave pessoal gratuita), país BR.
- **Cache local** (banco no celular) com o Brasil inteiro. Baixa na primeira
  abertura e atualiza em segundo plano uma vez por semana. Funciona sem sinal na
  estrada.
- **Campos usados:** nome, operador, coordenadas, endereço, conectores (tipo e kW),
  número de pontos, preço (texto livre do Open Charge Map), status, data da última
  verificação.
- **Lacunas de cobertura:** o dono pode **cadastrar um posto à mão** (fica só no
  celular) e **marcar favoritos**. Fundir dados do OpenStreetMap fica para depois.

### 7.4 Rota, endereço e clima

- **Rota:** OpenRouteService (chave gratuita; 2.000 rotas/dia), perfil carro, **com
  altitude** (`elevation=true`), para ter subidas e descidas por trecho.
- **Busca de endereço:** geocodificação do OpenRouteService (mesma chave).
- **Clima:** Open-Meteo (sem chave): temperatura, vento (velocidade e direção) e chuva
  em pontos da rota a cada ~50 km, no horário previsto de passagem.
- **Mapa no celular:** MapLibre com mapas do OpenFreeMap (grátis, sem chave).

### 7.5 Chaves de API

Digitadas na tela de Ajustes na primeira abertura e guardadas só no celular. Motivo:
o repositório é público e o APK gerado no GitHub pode ser baixado por terceiros. O
README explica como criar as chaves do Open Charge Map e do OpenRouteService.

## 8. Modelo de consumo

Para cada trecho da rota (pedaços de ~1 km da linha com altitude):

```
energia_rodas = massa_total·g·Crr·d               (rolagem; chuva aumenta Crr ~15%)
              + ½·ρ·CdA·(v + vento_contra)²·d     (ar)
              + massa_total·g·Δh                  (subida; descida vira regeneração)
energia_bateria = energia_rodas_positiva / η_motor
                − energia_rodas_negativa · η_regen
                + P_auxiliar(temperatura) · tempo
consumo_trecho = energia_bateria · k_referência · fator_pessoal
```

- `massa_total` = massa do carro + passageiros e carga (informados no plano).
- `v` = velocidade média do trecho segundo a rota, ajustada pelo **ritmo** do
  motorista (−10% a +10%; padrão 0) e limitada à velocidade de cruzeiro máxima
  escolhida (padrão 110 km/h).
- `P_auxiliar` sobe com calor (ar-condicionado) e com frio abaixo de ~10 °C
  (aquecimento e bateria LFP mais lenta).
- `k_referência` é calculado para que, em condições de referência (plano, 25 °C, sem
  vento, ciclo misto cidade/estrada, só motorista), o consumo fique igual ao consumo
  base da seção 7.1.
- Coeficientes exatos (`Crr`, `η`, curva de `P_auxiliar`, ciclo de referência) ficam
  com quem constrói; precisam ter testes automáticos.

**Calibração pessoal:** depois de uma viagem, o dono informa km rodados e o consumo
que o painel do carro mostrou (km/kWh ou kWh/100 km), ou a carga de saída e de
chegada. O app compara com o previsto para o mesmo trajeto e atualiza o fator
pessoal por média móvel (peso maior para viagens mais longas). O histórico fica
visível na tela do carro.

## 9. Planejador de viagem

**Entradas:** origem (padrão: posição atual), destino, carga atual (%), passageiros e
carga (kg), ritmo, reserva mínima (padrão **15%**), carga máxima normal (padrão
**80%**), filtros de posto (padrão: CCS2, mínimo 50 kW), horário de saída (padrão:
agora).

**Regra:** escolher postos num corredor ao longo da rota (padrão 5 km de desvio) que
**minimizem o tempo total** (direção + recarga + desvio), sem a carga prevista cair
abaixo da reserva em ponto nenhum. Preferir menos paradas quando a diferença de tempo
for pequena. Carregar só o necessário para a próxima etapa mais a reserva, até o
limite de 80%. Passar de 80% só quando não houver outro jeito. O algoritmo (guloso,
busca em grafo etc.) fica com quem constrói.

**Saídas:**
- Lista de paradas, cada uma com nome, km, horário previsto de chegada, carga ao
  chegar, carga alvo, minutos de recarga, kWh e custo.
- Chegada ao destino com a carga prevista.
- Totais: distância, tempo dirigindo, tempo carregando, tempo total, kWh e custo.
- Gráfico da carga (%) ao longo dos km.

**Ajustes à mão:** trocar uma parada por outro posto da lista (o resto é
recalculado) e mudar a carga alvo de uma parada.

**Preço:** usar o preço do posto quando houver número legível; senão, preço padrão
editável (padrão R$ 2,00/kWh em DC e R$ 1,00/kWh em AC).

**Sem caminho possível** (nenhum posto alcançável): avisar claramente onde falta
cobertura, em vez de traçar um plano arriscado.

## 10. Telas do celular

Maquete: canvas "Ora5Maps telas" (6 telas).

**Visual:**
- Tema claro.
- Vermelho (#D7263D) como cor de destaque: botões principais, item ativo, seleção
  e o carro.
- Verde para carga e postos DC, azul para rota e postos AC, âmbar perto da reserva,
  vermelho abaixo da reserva.
- A posição atual no mapa é o **Ora 5 em 3D**, vermelho, girando conforme a direção
  do GPS (sprites do modelo renderizados por ângulo).
- **Foto do Ora 5** na tela Carro e no painel do carro. O app vem com uma ilustração
  do carro; o dono escolhe uma foto na galeria (do próprio carro, por exemplo) para
  substituir. Nenhuma foto de terceiros vai no app.

Navegação inferior: **Mapa · Viagem · Carro · Ajustes**. Celular aberto (Fold): mapa
à esquerda e painel à direita. Fechado: uma tela por vez.

- **Mapa:** postos com pinos coloridos por potência. Filtros: conector, potência
  mínima, DC/AC, operador, favoritos. Tocar no posto mostra detalhes, carga prevista
  ao chegar lá vindo de onde estou, e os botões "Navegar no Maps" e "Favoritar".
- **Viagem:** formulário de entrada → "Planejar" → rota no mapa com paradas, cartões
  por trecho, gráfico de carga e totais. Botões: **"Iniciar viagem"** (ativa o painel
  no carro) e **"Abrir no Google Maps"**.
- **Carro:** escolher BEV58 ou BEV45, editar os parâmetros das seções 7.1 e 7.2, ver o
  fator pessoal e o histórico de viagens. Botão "Registrar viagem real".
- **Ajustes:** chaves de API, preços padrão, filtros padrão, reserva e carga máxima
  padrão, atualizar a base de postos agora.

## 11. Tela do carro (Android Auto)

App de **ponto de interesse** (`androidx.car.app.category.POI`; a categoria
CHARGING foi descontinuada na Car App Library 1.3). Usa `MapWithContentTemplate` com
**mapa desenhado pelo próprio app** (permissões `androidx.car.app.MAP_TEMPLATES` e
`androidx.car.app.ACCESS_SURFACE`). Assim, a tela do carro mostra no mapa:
- o Ora 5 em 3D;
- a linha da rota;
- os postos numerados;

e, ao lado, listas e painéis. O Google Maps continua fazendo a navegação curva a
curva. Se o mapa próprio falhar em algum aparelho, a alternativa é o mapa com pinos
desenhado pelo Android Auto, sem o carro 3D.

- **Início:** "Viagem ativa" (se houver), "Postos perto", "Postos na rota".
- **Viagem ativa:** próxima parada, km até ela, horário previsto, carga prevista ao
  chegar, minutos de recarga, custo. Depois, as demais paradas e os totais. Botões:
  - **"Navegar"**: abre o Google Maps até a próxima parada (intent de navegação do
    Android Auto).
  - **"Atualizar %"**: o dono informa a carga real em poucos toques (grade de valores
    ou +/−) e o plano é recalculado.
  - **"Próxima etapa"**: depois de recarregar, passa para o trecho seguinte.
- **Postos perto / na rota:** mapa com pinos + lista (nome, distância, kW, conectores,
  preço). Detalhe do posto com "Navegar".
- **Acompanhamento:** durante a viagem ativa, um serviço em primeiro plano lê o GPS
  para atualizar km restantes e carga estimada, mesmo com o Maps na frente. As
  atualizações respeitam os limites de atualização de tela do Android Auto.

Navegação trecho a trecho (não a rota inteira de uma vez): o Maps desenha só até a
próxima parada, o que evita o limite de paradas por link e o risco de o Maps escolher
outro caminho para a viagem toda.

No celular, "Abrir no Google Maps" manda a rota completa com as paradas por link
quando o número de paradas couber no limite do Maps; senão, abre só o primeiro trecho.

## 12. Técnica

- Kotlin; Jetpack Compose no celular; Car App Library no carro.
- MapLibre Android + OpenFreeMap no celular e na superfície do carro (o mesmo estilo
  de mapa nos dois); Room para o cache; WorkManager para atualizar os
  postos; serviço de localização em primeiro plano durante a viagem.
- Cliente HTTP e serialização à escolha de quem constrói.
- GitHub Actions: testes de unidade + APK como artefato a cada push.
- **Assinatura fixa do APK** (chave guardada como segredo do GitHub Actions, nunca no
  código). Sem isso, cada build sai com assinatura diferente, o Android recusa a
  atualização e reinstalar apaga favoritos, calibração e histórico.
- Testes automáticos obrigatórios para: modelo de consumo (reproduz o Inmetro na
  referência; subida gasta, descida regenera; calor e velocidade aumentam o
  consumo), curva de recarga (30→80% do BEV58 ≈ 20 min), planejador (respeita a
  reserva; minimiza o tempo; avisa quando não há caminho) e montagem dos links do
  Google Maps.

## 13. Riscos

| Risco | Como lidar |
|---|---|
| Open Charge Map com lacunas no Brasil | Cadastro manual de postos; fundir OpenStreetMap depois. |
| Dados do carro não confirmados (AC, conector, massa, CdA, curva) | Tudo editável; a calibração pessoal corrige o consumo. |
| Rota do Maps diferente da rota calculada | Navegação trecho a trecho; recálculo ao atualizar a carga. |
| Limites dos modelos de tela do Android Auto | Telas simples; atualizar só quando muda algo relevante. |
| Cota gratuita do OpenRouteService | Uso pessoal fica muito abaixo de 2.000 rotas/dia. |

## 14. Quem decidiu o quê

**O dono decidiu:**
- Uso pessoal.
- Foco no Ora 5 BEV58 e BEV45.
- Caminho 1 (Google Maps + painel do app).
- Recarga do BEV45 igual à do BEV58.
- Tema claro, vermelho em destaque, foto do Ora 5 e o carro em 3D como marcador no
  mapa.

**Chamadas minhas (o dono pode mudar):**
- Só Android agora; CarPlay fora.
- Repositório Ora5Maps.
- Fontes de dados (Open Charge Map, OpenRouteService, Open-Meteo, OpenFreeMap).
- Chaves digitadas no app.
- Recarga AC de 6,6 kW.
- Reserva de 15% e carga máxima de 80%.
- Preços padrão.
- Navegação trecho a trecho.
- Assinatura fixa do APK.
- Layout para Fold.
- Cache do Brasil inteiro.
- Calibração pessoal.

## 15. Fica com quem constrói

- Algoritmo do planejador.
- Coeficientes exatos do modelo.
- Bibliotecas e versões.
- Visual da interface.
- Estrutura de pastas.
- Estratégia exata de cache.
