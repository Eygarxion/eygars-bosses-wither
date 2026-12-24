<p align="center"><img src="docs/logo.png" width="256" alt="Eygar's Bosses - Wither logosu"></p>

# Eygar's Bosses - Wither

Minecraft 1.21.1 için vanilla Wither'ı oyun sonu boss savaşına dönüştüren bir NeoForge modu.
Üç bağımsız Eygar's Bosses modundan biridir; diğerlerine ihtiyaç duymaz.

[English](README.md) · [Değişiklikler](CHANGELOG.md)

## Oyun İçi Görüntü

<p align="center"><img src="docs/screenshot.png" width="800" alt="Göğsündeki yıldız parlarken çimenli bir kıyının üstünde duran üç kafalı Wither"></p>
<p align="center"><em>Wither, üç kafalı uçuş evresinde.<br>Görüntü bir gölgelendirici paketiyle çekildi; paket moda dahil değildir.</em></p>

## Özellikler

- 768 can (ayarlanabilir), kendi hareketli modeli ve hitboxları olan dev, üç kafalı bir iskelet.
- Çağırmak için geniş bir açık alan gerekir. Doğuşundan itibaren çevresindeki toprak damar damar, yavaş yavaş çürür; arenasının dışındaki araziye dokunulmaz (mobGriefing gerekir). Doğuş sürerken heykel geri alınamaz.
- Üç kafasıyla uçar, hasar aldıkça kafa kaybeder ve kara evrelerinde elleriyle sürünür.
- Pençeler, yumruk darbeleri, yakalayıp fırlatma, sıçrayış, zehir gölü ve wither kafatasları (bazen wither gülü bırakır).
- İki kafası kaldığında hedefinin çevresindeki ruh kumundan üç hortlak çıkarır.
- Tek kafa ve düşük can kaldığında: savaş başına bir kez ölüm ışını.
- Göğsünde parlayan bir yıldız; tam olarak bir Nether Yıldızı düşürür.
- Kendi boss barı; isim etiketiyle adlandırılan Wither'da da çalışır. Ölüm ve çözülme efektleri.

Yalnızca Wither değişir. Diğer Eygar's Bosses modları kurulu değilse diğer bosslar ve yapıları vanilla kalır.

## Gereksinimler

| | Sürüm |
|---|---|
| Minecraft | 1.21.1 |
| NeoForge | 21.1.150 veya üstü (21.1.268 ile derlendi) |
| GeckoLib | 1.21.1 için 4.9 veya üstü (4.9.6 ile derlendi) |
| Java | 21 |

Mod hem sunucuda hem istemcilerde kurulu olmalıdır.

## Kurulum

1. Minecraft 1.21.1 için NeoForge 21.1.x kurun.
2. GeckoLib'i ve `eygars_wither-neoforge-1.21.1-<sürüm>.jar` dosyasını `mods` klasörüne koyun.

## Uyumluluk

- Tek başına veya diğer Eygar's Bosses modlarıyla (Ender Dragon, Wither, Elder Guardian) her birleşimde çalışır.
- Eski birleşik *Return to New Bosses* moduyla **birlikte kurmayın**: ikisi de aynı bossu değiştirir. 1.0.1 sürümünden beri NeoForge çökmek yerine açılışta durur ve çakışmayı gösterir.
- Wither'ın yapay zekâsını veya çizimini değiştiren başka modlar büyük olasılıkla çakışır.
- *Dead Meridian* kuruluyken Wither normal oynanışta kurulamaz, o mod Nether'ı kapatır. Komutla yine çağrılabilir.

## Return to New Bosses'tan geçiş

Önce dünyanın ve `config` klasörünün yedeğini alın.

1. `returntonewbosses-neoforge-1.21.1-*.jar` dosyasını `mods` klasöründen kaldırın.
2. İstediğiniz Eygar's Bosses modlarını ekleyin.
3. Eski moddaki `wither_miasma` varlığı bu moda otomatik eşlenir. Eski modla kaydedilmiş bir Wither durumunu korur (`Rtnb*` kayıt anahtarları aynen okunur).
4. Ayarlar artık `config/eygars_wither-common.toml` ve `config/eygars_wither-client.toml` dosyasından okunur. Değiştirdiğiniz değerleri korumak için `config/returntonewbosses-common.toml` dosyasındaki `general.animatedHitboxes` değerini ve `wither` bölümünü yeni dosyaya kopyalayın; anahtar adları değişmedi. Değiştirilmemiş değerler için bir şey yapmanız gerekmez.
5. Test komutları `/rted` ve `/rtnb` yerine artık `/eygarsbosses wither info | action <name> | heads <1-3>` altındadır.

Dünya ilk açıldığında NeoForge `returntonewbosses` modunun eksik olduğunu bildirir; bu beklenen bir durumdur.
Önceden oluşturulmuş yapılar olduğu gibi kalır; yeni arazi bu modla oluşturulur.

## Ayarlar

Tüm oynanış değerleri (can, hasar, menziller, ulti) `config/eygars_wither-common.toml` dosyasındadır. Oyun içinde: *Modlar* → *Eygar's Bosses - Wither* → *Yapılandırma* (Türkçe ve İngilizce).

## Komutlar

Operatörler (yetki seviyesi 2): `/eygarsbosses wither info | action <name> | heads <1-3>`

## Derleme

```
./gradlew build
```

ModDevGradle Minecraft, NeoForge ve GeckoLib'i indirir; jar `build/libs/` klasörüne yazılır. Java 21 gerekir.

Kurulu bir oyuna karşı, çevrimdışı (NeoForge yamalı istemci jar'ı, NeoForge universal jar'ı, GeckoLib ve oyun kütüphaneleri):

```
./gradlew build -Plocal_mc_dir=<oyun jar'larının klasörü> -Plocal_libs_dir=<kütüphanelerin klasörü>
```

## Yapay zekâ desteği

Bu mod bir yapay zekâ asistanının (Anthropic'in Claude'u) yoğun desteğiyle yazıldı: kodun, modellerin ve animasyonların
büyük kısmı yazarın yönlendirmesiyle asistan tarafından üretildi; savaşları geliştirme sırasında yazar oyunda denedi.
Bu sürümdeki üç moda ayırma ve kod incelemesi de asistanla yapıldı.

## Lisans

`META-INF/neoforge.mods.toml` dosyasında belirtildiği gibi tüm hakları saklıdır. GeckoLib kendi lisansı olan ayrı bir moddur
ve pakete dahil değildir. Kod, Mojang'ın resmî eşlemeleriyle Minecraft'a karşı derlenir; bu eşlemeler Mojang'ın lisansına tabidir.
