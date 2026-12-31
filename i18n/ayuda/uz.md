# Check GNC yordami

Check GNC — metan (CNG) uskunasi oʻrnatilgan mashinalar uchun bepul Android ilovasi. Bluetooth OBD-II adapter bilan u Check Engine chirogʻi yonishidan oldin metan nosozligini (odatda P0171, aralashma juda suyuq) oʻzi oʻchiradi. Boshqa nosozlik chiqsa, hech narsani oʻchirmaydi va ovoz hamda bildirishnoma bilan xabar beradi.

**Muhim:** ilova metan uskunasini sozlashning oʻrnini bosmaydi. Yaxshi sozlangan uskunada bu nosozlik kam uchrashi kerak. Agar tez-tez chiqsa (bir haftada 4 yoki undan koʻp marta oʻchirilsa ilova ogohlantiradi) yoki benzinda ham chiqsa, tekshirtiring. Oʻchirganda ilova mashina kompyuteri qilishga uringan aralashma tuzatishini tarixga yozib qoʻyadi: motor ishlab turgandagi va oʻchirish paytidagi. Agar metan uskunasi bu signalga amal qilmasa, gazda hech narsa tuzatilmaydi: qiymat aralashma kambagʻalligini bildiradi, qancha gaz yetishmasligini emas. Ketma-ket purkashli uskunalar (5-avlod) odatda unga amal qiladi: bunda faqat gazda uzoq qiymatning juda musbat boʻlishi odatda uskunani tekshirish yoki sozlash kerakligini bildiradi.

## Nima kerak

- Android 8 yoki undan yangi telefon.
- **Klassik Bluetoothli ELM327** adapter, arzonlaridan. Odatda OBDII, OBD2 yoki V-LINK deb ataladi. **Bluetooth LE (BLE) yoki Wi-Fi adapterlar ishlamaydi**.

## Oʻrnatish

1. [check-gnc.apk](https://github.com/gabriel-tandil/check-gnc/releases/latest/download/check-gnc.apk) faylini yuklab oling.
2. Faylni oching. Android ilova nomaʼlum manbadan ekanini aytadi, chunki u Play Marketdan emas: shu manbadan (brauzer yoki fayl menejeri) ilova oʻrnatishga ruxsat bering.
3. Yangi versiyalar ham xuddi shunday, eskisining ustidan oʻrnatiladi, sozlamalar yoʻqolmaydi.

## Birinchi marta

1. Adapterni mashinaning OBD raz'yomiga, rul ostiga ulang va kalitni buring (oʻt oldirmasdan).
2. Telefonning Bluetooth sozlamalarida adapter bilan juftlang (odatiy PIN: 1234 yoki 0000).
3. Check GNC ni oching va soʻralgan ruxsatlarni bering. Biror ruxsat yetishmasa, **{{permisos_titulo}}** kartasi chiqadi.
4. **{{adaptador_titulo}}** boʻlimida adapterni tanlang. Roʻyxatda boʻlmasa, **{{actualizar_lista}}** tugmasini bosing.
5. **{{auto_titulo}}** boʻlimida mashina Bluetoothini (magnitola yoki qoʻl bilan ushlamasdan gaplashish tizimi) tanlang. Shunda telefon mashinaga har ulanganda ilova oʻzi ishga tushadi, tushib ketganingizda toʻxtaydi.
6. **{{revisar_ahora}}** tugmasini bosing. Yuqoridagi holat kartasi mashina Bluetoothi va adapter ulanganmi-yoʻqmi koʻrsatadi.
7. Metan sabab boʻladigan kod chiqqanda **{{es_del_gnc}}** tugmasini bosing. Shundan keyin u oʻzi oʻchiriladi. Uni **{{conocidos_titulo}}** boʻlimida qoʻlda ham yozish mumkin.

## Har kuni

Ilovani ochish shart emas. Telefon mashinaga ulangan ekan:

- U har bir necha daqiqada tekshiradi. Faqat metan kodlari boʻlsa, ularni oʻchiradi va Check Engine oʻchganini tekshiradi.
- Boshqa nosozlik chiqsa, **hech narsa oʻchirilmaydi**, chunki oʻchirish barcha kodlarni birga oʻchiradi va ogohlantirish yoʻqolardi. Ovoz va bildirishnoma bilan xabar beradi. Nima ekanini bilsangiz, ekranda **{{borrar_todo_igual}}** bor.
- **{{viaje_titulo}}** boʻlimida yoʻlda faralarni yoqish eslatmasi va dvigatel qizishi haqida ogohlantirish bor. **{{cinturon_titulo}}** ham bor, boshida oʻchiq, kamar taqilmaganda ogohlantirmaydigan mashinalar uchun.
- 3 daqiqa va undan uzoq har bir safardan keyin **{{historial}}** boʻlimiga xulosa yozadi: davomiyligi, eng yuqori harorat va aralashma tuzatishi. Buning uchun safar ogohlantirishlaridan kamida bittasi yoqilgan boʻlishi kerak.
- **{{anotar}}** tugmasi (ekran tepasida) bilan ilova oʻzi bila olmaydigan narsa haqida vaqti bilan qayd qoldirasiz. Bir bosishda: **{{nota_nafta}}**, **{{nota_gas}}**, **{{nota_fuerza}}**. Boshqa narsa ham yozish mumkin, masalan, qancha suv quyganingizni. Mashina haydayotgan boʻlsangiz, buni yoʻlovchi qilsin.

### Faqat dvigatel oʻchiq paytda oʻchiradigan mashinalar

Baʼzi mashinalar dvigatel ishlab turganda kodlarni oʻchirishga yoʻl qoʻymaydi. Ilova buni oʻzi sezadi, xabar beradi va **{{conocidos_titulo}}** boʻlimida koʻrsatadi («{{motor_parado_titulo}}»). Bunday mashinalarda ilova soʻraganda, yetib kelgach dvigatelni oʻchiring va ovoz oʻchirish mumkinligini aytmaguncha **kalitni bir necha soniya yoqilgan holda qoldiring**.

## Sozlamalar

- **{{segundo_titulo}}**: «{{mantener_activa}}» va «{{monitoreo_siempre}}».
- **{{conocidos_titulo}}**: oʻzi oʻchiriladigan kodlar va «{{borrar_inicio_titulo}}» (yoqilgan boʻlsa, har safarda koʻpi bilan bir marta oʻchiradi).
- **{{config_titulo}}**: til va birliklar.
- **{{app_activa_corto}}** (yuqorida, «{{estado}}» ichida): ilova ishga tushishini yoki tekshirishini istamasangiz, oʻchiring. **{{borrar_auto_titulo}}** («{{conocidos_titulo}}» ichida): oʻchiq boʻlsa faqat oʻqiydi va hech narsani oʻchirmaydi; texnik koʻrik yoki ustaga borishdan oldin foydali.
- Baʼzi telefonlar (Xiaomi, Samsung, Huawei va boshqalar) fonda ishlaydigan ilovalarni yopadi. Ilova oʻzi ishga tushmay qolsa, telefon sozlamalarida uni batareyani tejash roʻyxatidan chiqaring.

## Koʻp uchraydigan muammolar

- **«{{adaptador_no_encontrado}}»**: adapter ulanganini, kalit yoqilganini va telefon bilan juftlanganini tekshiring.
- **«{{adaptador_no_contesta}}»**: adapterni chiqarib, qayta ulang; baʼzilari qotib qoladi.
- **«{{auto_no_responde}}»**: adapter ishlayapti, lekin mashina kompyuteri javob bermayapti. Kalitni buring.
- **«{{con_sigue_obd}}»**: dvigatel ishlab turganda mashina Bluetooth'i uzildi (telefon bilan uzoqlashdingiz yoki magnitola boshqa telefonga ulandi). Koʻp magnitolalar keyingi oʻt oldirishgacha oʻzi qayta ulanmaydi; shu vaqtda ilova safarni bevosita adapter orqali davom ettiradi va mashinani oʻchirganingizda toʻxtaydi.
- Adapter BLE yoki Wi-Fi boʻlsa, ishlamaydi: klassik Bluetoothli adapter kerak.

## Biror narsa ishlamasa

**{{historial}}** boʻlimida **{{compartir}}** tugmasini bosing va faylni yuboring. Unda adapter va mashina maʼlumotlari (mashinaning seriya raqamisiz) hamda har bir tekshiruvda nima boʻlgani bor, muammoni topish uchun. Uni ilovani sizga bergan odamga yuboring yoki [GitHub](https://github.com/gabriel-tandil/check-gnc/issues) da xabar qoldiring.
