# Ora5Maps

App Android pessoal para o GWM Ora 5 (BEV58 e BEV45):

- mapa com os eletropostos do Brasil (Open Charge Map), filtros por conector e potência;
- consumo realista: parte da autonomia do Inmetro e ajusta por velocidade, relevo, clima, peso e o seu jeito de dirigir;
- planeja viagens com paradas de recarga, tempo, energia e custo;
- mostra a viagem e os postos no Android Auto, com o Google Maps navegando.

Uso pessoal, instalado fora da Play Store. Sem CarPlay.

## Compilar

Precisa de JDK 17 ou mais novo.

```bash
bash scripts/setup-android-sdk.sh   # só na primeira vez: instala o Android SDK e grava local.properties
./gradlew :core:test :app:testDebugUnitTest :app:assembleDebug
```

O APK fica em `app/build/outputs/apk/debug/app-debug.apk`. O GitHub Actions compila a cada push e publica o APK como artefato `Ora5Maps-apk`.

## Estrutura

- `core/`: Kotlin puro (carro, curva de recarga, consumo, planejador, APIs). Testa sem Android.
- `app/`: o app Android (telas, cache, Android Auto).
- `docs/superpowers/`: design e plano de implementação.
