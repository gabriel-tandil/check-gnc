<!-- Generado desde i18n/ayuda/pt.md: editá la plantilla y corré i18n/generar_ayuda.py. -->
# Ajuda do Check GNC

Check GNC é um app gratuito para Android pensado para carros com GNV. Com um adaptador OBD-II Bluetooth, ele apaga sozinho a falha do GNV (normalmente P0171, mistura pobre) antes que acenda o Check Engine. Se aparecer outra falha, não apaga nada e avisa por voz e com uma notificação.

**Importante:** o app não substitui a calibração do kit. Com um kit bem calibrado essa falha deveria ser rara. Se aparecer com frequência (o app avisa se for apagada 4 vezes ou mais em uma semana) ou também na gasolina, leve para revisar. Ao apagar, ele anota no histórico a correção de mistura que o computador tentava fazer, com o motor ligado e ao apagar. Se o kit de GNV não segue esse sinal, no gás não corrige nada: o valor indica que ele vê a mistura pobre, não quanto gás falta. Os kits de injeção sequencial (5ª geração) normalmente seguem o sinal: neles, um valor longo muito positivo só no gás costuma indicar que é preciso revisar ou calibrar o kit.

## O que você precisa

- Um celular com Android 8 ou mais novo.
- Um adaptador **ELM327 Bluetooth clássico**, dos baratos. Costuma se chamar OBDII, OBD2 ou V-LINK. Adaptadores **Bluetooth LE (BLE) ou Wi-Fi não funcionam**.

## Instalar

1. Baixe o [check-gnc.apk](https://github.com/gabriel-tandil/check-gnc/releases/latest/download/check-gnc.apk).
2. Abra o arquivo. O Android avisa que o app é de origem desconhecida, porque não vem da Play Store: permita instalar apps dessa fonte (o navegador ou o gerenciador de arquivos).
3. As versões novas são instaladas do mesmo jeito, por cima da anterior, sem perder a configuração.

## A primeira vez

1. Conecte o adaptador na tomada OBD do carro, embaixo do volante, e ligue a ignição.
2. Nas configurações de Bluetooth do celular, pareie o adaptador (PIN habitual: 1234 ou 0000).
3. Abra o Check GNC e aceite as permissões que ele pede. Se faltar alguma, aparece o cartão **Faltam permissões**.
4. Em **Adaptador OBD**, escolha o adaptador. Se não estiver na lista, toque em **Atualizar lista**.
5. Em **Iniciar com o carro (pelo Bluetooth dele)**, escolha o Bluetooth do carro (o do rádio ou do viva-voz). Assim o app começa sozinho toda vez que o celular se conecta ao carro, e para quando você desce.
6. Toque em **Verificar agora**. No alto, o cartão de estado mostra se o Bluetooth do carro e o adaptador estão conectados.
7. Quando aparecer o código gerado pelo GNV, toque em **É do GNV**. A partir daí ele é apagado sozinho. Também dá para digitar em **Códigos do GNV (apagados automaticamente)**.

## No dia a dia

Não é preciso abrir o app. Enquanto o celular está conectado ao carro:

- Ele verifica a cada poucos minutos. Se houver só códigos do GNV, apaga e confere que o Check Engine ficou apagado.
- Se aparecer outra falha, **não apaga nada**, porque apagar remove todos os códigos juntos e o aviso se perderia. Avisa por voz e com uma notificação. Se você já sabe o que é, na tela há **Apagar tudo mesmo assim…**.
- Em **Avisos durante a viagem** ficam o lembrete de faróis na estrada e o aviso de motor quente. Também há o **Lembrete do cinto**, desligado de início, para carros que não avisam do cinto.
- Ao terminar cada viagem de 3 minutos ou mais, anota em **Histórico** um resumo: duração, temperatura máxima e correção de mistura. É preciso ter algum aviso de viagem ativado.
- Com **Anotar** (no topo da tela) você deixa uma nota com a hora de algo que o app não tem como saber sozinho. Com um toque: **Passei para gasolina**, **Passei para gás**, **Falta força**. Também dá para escrever outra coisa, por exemplo quanta água você adicionou. Se estiver dirigindo, peça a um passageiro.

### Carros que só apagam com o motor desligado

Alguns carros não deixam apagar os códigos com o motor ligado. O app percebe sozinho, avisa e mostra em **Códigos do GNV (apagados automaticamente)** ("Este carro só apaga com o motor desligado"). Nesses carros, quando o app pedir, ao chegar desligue o motor e **deixe a ignição ligada por alguns segundos**, até a voz dizer que já pode desligar.

## Configurações

- **Segundo plano e avisos**: "Iniciar sozinho ao ligar o celular" e "Verificar sempre, mesmo fora do carro".
- **Códigos do GNV (apagados automaticamente)**: os códigos que são apagados sozinhos e "Apagar os pendentes só no início da viagem" (ativado, apaga no máximo uma vez por viagem).
- **Configurações**: idioma e unidades.
- **Ativo** (em cima, em Status): desligue se não quiser que o app inicie nem verifique. **Apagar sozinho as falhas do GNV** (em Códigos do GNV (apagados automaticamente)): desligado, só lê e não apaga nada; útil antes da inspeção ou para levar o carro à oficina.
- Alguns celulares (Xiaomi, Samsung, Huawei e outros) fecham os apps que trabalham em segundo plano. Se o app deixar de iniciar sozinho, tire-o da otimização de bateria nas configurações do celular.

## Problemas frequentes

- **"O adaptador não foi encontrado (carro desligado ou longe?)"**: confira se o adaptador está conectado, com a ignição ligada, e pareado com o celular.
- **"O adaptador não responde: conecta por Bluetooth, mas não responde"**: desconecte o adaptador e conecte de novo; alguns travam.
- **"O carro não responde (ignição desligada?)"**: o adaptador funciona, mas o computador do carro não responde. Ligue a ignição.
- **"caiu, segue pelo OBD"**: o Bluetooth do carro caiu com o motor ligado (você se afastou com o celular, ou o rádio se conectou a outro celular). Muitos rádios só se reconectam na próxima partida; enquanto isso o app segue a viagem direto pelo adaptador, e para quando você desliga o carro.
- Se o adaptador for BLE ou Wi-Fi, não vai funcionar: é preciso um Bluetooth clássico.

## Se algo não funcionar

Em **Histórico**, toque em **Compartilhar** e envie o arquivo. Ele traz os dados do adaptador e do carro (sem o número de série do carro) e o que aconteceu em cada verificação, para poder achar o problema. Envie para quem te passou o app ou abra um aviso no [GitHub](https://github.com/gabriel-tandil/check-gnc/issues).

---

[العربية](ar.md) · [বাংলা](bn.md) · [English](en.md) · [Español](es.md) · [فارسی](fa.md) · [हिन्दी](hi.md) · [Հայերեն](hy.md) · [Italiano](it.md) · [Русский](ru.md) · [ไทย](th.md) · [Українська](uk.md) · [اردو](ur.md) · [Oʻzbekcha](uz.md) · [中文](zh.md)
