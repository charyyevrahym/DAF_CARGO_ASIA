# Şahsy çat · Code 9

Ulag eýesi we sürüji bir gezeklik kod bilen birikdirilýär. Telefonda diňe roly saýlamak habarlara ygtyýar bermeýär. Çat GPS-iň işjeňligine bagly däl. Sürüji ulag sürýän wagty telefony ulanmaly däl.

## Habarlar

- Tekstde 2 000 nyşana çenli ýazyp bolýar. Jogap berlende salgylanma hem şol çäge girýär. Gözleg diňe şu enjamdaky habarlary öz içine alýar.
- Mikrofon diňe düwme basylyp, rugsat berlenden soň ulanylýar. Çat arka plana geçende ýazgy ýatyrylýar. Bir ýazgy 60 sekuntdan uzyn bolup bilmeýär. Täze ses habarlarynda ölçenen ses derejesi we dowamlylygy goşundynyň ýazgy meýdanynda saklanýar.
- JPEG we PNG suratlar iberilmezden öň gysylýar. MP4 wideo, PDF ýa-da TXT resminamasy 256 KiB-den uly bolsa ret edilýär. Wideony açmak üçin degişli kodek telefonda bolmaly.
- Ýerleşiş diňe aýratyn saýlananda paýlaşylýar. Koordinaty el bilen girizip ýa-da rugsat bilen bir gezeklik GPS ölçegini alyp bolýar.
- Ýerli nobat we taryh iň köp 1 000 habary hem-de 64 MiB goşundyny saklaýar. Ýer gutarsa täze habar saklanmaýar. Ýerli taryhy arassalamak nobatdaky habarlary pozmaýar.
- Habar serwerde tassyklanandan soň iberilen hasaplanýar. Kabul ediji enjam ony SQLite-da saklanda gowşan hasaplanýar. Çat açyk wagty habar ekranda görünse okalyş belgisi goýulýar. Bu bellik adamyň habary okandygyna kepil geçmeýär.

## Baglanyşyk we gizlinlik

Tor dikeldilende WorkManager ibermek işini täzeden meýilleşdirýär. Maglumatlar 20 habarly böleklerde alynýar. Arka planda Android barlagy gijikdirip biler. Bildirişde habaryň mazmuny görkezilmeýär. Çat açyk wagty işjeňlik 90 sekunt aralyk bilen täzelenýär.

Aýratyn habary şu enjamdan pozmak serwerdäki we beýleki enjamdaky nusgasyny üýtgetmeýär. Serwerdäki resminamalara ygtyýar şol bir birikmäniň iki agzasy bilen çäklenýär. Firebase taslamasynyň dolandyryjylarynyň elýeterliligi saklanýar. Uçdan uja şifrleme göz öňünde tutulmady.

## Täze düzgünler

MP4 üçin iki enjamda hem Code 9 gerek. Öňki enjam täze MIME görnüşini okap bilmez. Iki enjam täzelenenden soň, tassyklanan taslamada düzgünleri ýerleşdirmezden öň ýerli Firestore emulýatorynda GPS we çat synaglaryny geçiriň. [Firestore kwotalary](https://firebase.google.com/docs/firestore/quotas) geçilse, habarlaryň iberilmegi ýa-da alynmagy wagtlaýyn saklanyp biler.
