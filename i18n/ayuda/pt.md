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
3. Abra o Check GNC e aceite as permissões que ele pede. Se faltar alguma, aparece o cartão **{{permisos_titulo}}**.
4. Em **{{adaptador_titulo}}**, escolha o adaptador. Se não estiver na lista, toque em **{{actualizar_lista}}**.
5. Em **{{auto_titulo}}**, escolha o Bluetooth do carro (o do rádio ou do viva-voz). Assim o app começa sozinho toda vez que o celular se conecta ao carro, e para quando você desce.
6. Toque em **{{revisar_ahora}}**. No alto, o cartão de estado mostra se o Bluetooth do carro e o adaptador estão conectados.
7. Quando aparecer o código gerado pelo GNV, toque em **{{es_del_gnc}}**. A partir daí ele é apagado sozinho. Também dá para digitar em **{{conocidos_titulo}}**.

## No dia a dia

Não é preciso abrir o app. Enquanto o celular está conectado ao carro:

- Ele verifica a cada poucos minutos. Se houver só códigos do GNV, apaga e confere que o Check Engine ficou apagado.
- Se aparecer outra falha, **não apaga nada**, porque apagar remove todos os códigos juntos e o aviso se perderia. Avisa por voz e com uma notificação. Se você já sabe o que é, na tela há **{{borrar_todo_igual}}**.
- Em **{{viaje_titulo}}** ficam o lembrete de faróis na estrada e o aviso de motor quente. Também há o **{{cinturon_titulo}}**, desligado de início, para carros que não avisam do cinto.
- Ao terminar cada viagem de 3 minutos ou mais, anota em **{{historial}}** um resumo: duração, temperatura máxima e correção de mistura. É preciso ter algum aviso de viagem ativado.
- Com **{{anotar}}** (no topo da tela) você deixa uma nota com a hora de algo que o app não tem como saber sozinho. Com um toque: **{{nota_nafta}}**, **{{nota_gas}}**, **{{nota_fuerza}}**. Também dá para escrever outra coisa, por exemplo quanta água você adicionou. Se estiver dirigindo, peça a um passageiro.

### Carros que só apagam com o motor desligado

Alguns carros não deixam apagar os códigos com o motor ligado. O app percebe sozinho, avisa e mostra em **{{conocidos_titulo}}** ("{{motor_parado_titulo}}"). Nesses carros, quando o app pedir, ao chegar desligue o motor e **deixe a ignição ligada por alguns segundos**, até a voz dizer que já pode desligar.

## Configurações

- **{{segundo_titulo}}**: "{{mantener_activa}}" e "{{monitoreo_siempre}}".
- **{{conocidos_titulo}}**: os códigos que são apagados sozinhos e "{{borrar_inicio_titulo}}" (ativado, apaga no máximo uma vez por viagem).
- **{{config_titulo}}**: idioma e unidades.
- **{{app_activa_corto}}** (em cima, em {{estado}}): desligue se não quiser que o app inicie nem verifique. **{{borrar_auto_titulo}}** (em {{conocidos_titulo}}): desligado, só lê e não apaga nada; útil antes da inspeção ou para levar o carro à oficina.
- Alguns celulares (Xiaomi, Samsung, Huawei e outros) fecham os apps que trabalham em segundo plano. Se o app deixar de iniciar sozinho, tire-o da otimização de bateria nas configurações do celular.

## Problemas frequentes

- **"{{adaptador_no_encontrado}}"**: confira se o adaptador está conectado, com a ignição ligada, e pareado com o celular.
- **"{{adaptador_no_contesta}}"**: desconecte o adaptador e conecte de novo; alguns travam.
- **"{{auto_no_responde}}"**: o adaptador funciona, mas o computador do carro não responde. Ligue a ignição.
- **"{{con_sigue_obd}}"**: o Bluetooth do carro caiu com o motor ligado (você se afastou com o celular, ou o rádio se conectou a outro celular). Muitos rádios só se reconectam na próxima partida; enquanto isso o app segue a viagem direto pelo adaptador, e para quando você desliga o carro.
- Se o adaptador for BLE ou Wi-Fi, não vai funcionar: é preciso um Bluetooth clássico.

## Se algo não funcionar

Em **{{historial}}**, toque em **{{compartir}}** e envie o arquivo. Ele traz os dados do adaptador e do carro (sem o número de série do carro) e o que aconteceu em cada verificação, para poder achar o problema. Envie para quem te passou o app ou abra um aviso no [GitHub](https://github.com/gabriel-tandil/check-gnc/issues).
