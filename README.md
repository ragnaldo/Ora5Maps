# Ora5Maps

App Android pessoal para o GWM Ora 5 (BEV58 e BEV45):

- mapa com os eletropostos do Brasil (Open Charge Map), filtros por conector e potência;
- consumo realista: parte da autonomia do Inmetro e ajusta por velocidade, relevo, clima, peso e o seu jeito de dirigir;
- planeja viagens com paradas de recarga, tempo, energia e custo;
- acompanha a viagem pelo GPS e mostra a viagem e os postos no Android Auto, com o Google Maps navegando.

Uso pessoal, instalado fora da Play Store. Sem CarPlay.

## Instalar

1. No GitHub, abra **Actions**, escolha a execução mais recente (verde) e baixe o artefato **Ora5Maps-apk**.
2. Descompacte e abra o `app-release.apk` no celular. Permita "instalar apps desconhecidos" para o navegador ou o gerenciador de arquivos quando o Android pedir.
3. Atualizações: baixe o APK novo e instale por cima. Os dados continuam.

## Liberar no Android Auto

Apps fora da Play Store só aparecem no Android Auto com o modo desenvolvedor:

1. No celular, abra as configurações do Android Auto.
2. Toque 10 vezes em **Versão** e confirme o modo desenvolvedor.
3. No menu ⋮ → **Configurações do desenvolvedor**, ligue **Fontes desconhecidas**.
4. Conecte no carro: o Ora5Maps aparece entre os apps.

## Chaves gratuitas (uma vez)

O app usa dois serviços gratuitos que pedem uma chave pessoal:

- **Open Charge Map** (postos): crie uma conta em openchargemap.org, vá em *My Profile → My Apps → Register an application* e copie a chave.
- **OpenRouteService** (rotas): crie uma conta em openrouteservice.org, vá em *Dashboard → Tokens*, crie um token gratuito e copie.

No app, abra **Ajustes** e cole cada chave no campo dela. Depois toque em **Atualizar postos agora**.

O clima (Open-Meteo) e o mapa (OpenFreeMap) não precisam de chave.

**APK só para você, com as chaves já dentro:** crie `keys.properties` na raiz do projeto (o Git ignora esse arquivo) com

```
ORA5_OCM_KEY=sua-chave-do-open-charge-map
ORA5_ORS_KEY=sua-chave-do-openrouteservice
```

e compile. O app já abre com elas; uma chave digitada em Ajustes vale mais. Não distribua esse APK: quem o tiver usa a sua cota. Nunca faça commit desse arquivo.

## Onde ficam os dados

Tudo fica só no celular: as chaves, o carro, o histórico de viagens, a foto do carro e o cache de postos. Nada vai para servidor próprio. O app só conversa com os serviços acima para buscar postos, rotas, clima e mapa.

## Assinatura do APK

O APK de release é assinado sempre com a mesma chave. É ela que deixa instalar uma versão nova por cima da antiga.

**Nunca apague o arquivo da chave de assinatura (`ora5maps.jks`) nem as senhas.** Sem eles, a próxima versão não instala por cima: será preciso desinstalar o app e perder os dados.

No GitHub, a chave fica nos segredos do repositório (`KEYSTORE_BASE64`, `ORA5_KEYSTORE_PASSWORD`, `ORA5_KEY_ALIAS`, `ORA5_KEY_PASSWORD`). Sem esses segredos, o Actions avisa e gera o APK com assinatura debug, num artefato chamado **`Ora5Maps-apk-SEM-ASSINATURA-FIXA`**. Não instale esse por cima do app assinado: o Android recusa, e desinstalar apaga carro, viagens e chaves. Use só o artefato `Ora5Maps-apk`.

## Compilar

Precisa de JDK 17 ou mais novo.

```bash
bash scripts/setup-android-sdk.sh   # só na primeira vez: instala o Android SDK e grava local.properties
./gradlew :core:test :app:testDebugUnitTest :app:assembleDebug
```

O APK de teste fica em `app/build/outputs/apk/debug/app-debug.apk`. Para o release assinado, defina `ORA5_KEYSTORE_PATH`, `ORA5_KEYSTORE_PASSWORD`, `ORA5_KEY_ALIAS` e `ORA5_KEY_PASSWORD` e rode `./gradlew :app:assembleRelease`.

## Android Auto: conferir no carro

O mapa próprio da tela do carro (Ora 5 em 3D, rota azul e postos numerados) não foi visto num Android Auto de verdade durante o desenvolvimento: os testes rodam sem tela de carro. A conferência fica com você:

1. Libere o Android Auto como acima.
2. No carro (ou no Desktop Head Unit do Android SDK, com "Iniciar servidor da unidade principal"), abra o Ora5Maps.
3. Confira: carro no centro, rota azul, pinos numerados. Se o mapa falhar 3 vezes seguidas, o app passa sozinho para os pinos do próprio Android Auto. Em Ajustes → "Mapa do carro" dá para escolher "Padrão do Android Auto" de vez.

## Estrutura

- `core/`: Kotlin puro (carro, curva de recarga, consumo, planejador, APIs). Testa sem Android.
- `app/`: o app Android (telas, cache, viagem ativa, Android Auto).
- `docs/superpowers/`: design e plano de implementação.
