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

## Android Auto: conferir no carro

O mapa próprio da tela do carro (Ora 5 em 3D, rota azul e postos numerados) não foi visto num Android Auto de verdade durante o desenvolvimento: os testes rodam sem tela de carro. A conferência fica com você:

1. Instale o APK no celular.
2. No app Android Auto do celular, toque 10 vezes em "Versão" para ligar o modo desenvolvedor. No menu ⋮ → "Configurações do desenvolvedor", ligue "Fontes desconhecidas".
3. No carro (ou no Desktop Head Unit do Android SDK, com "Iniciar servidor da unidade principal"), abra o Ora5Maps.
4. Confira: carro no centro, rota azul, pinos numerados. Se o mapa falhar 3 vezes seguidas, o app passa sozinho para os pinos do próprio Android Auto. Em Ajustes → "Mapa do carro" dá para escolher "Padrão do Android Auto" de vez.
