# Hanife Teyze Güvenli Arama

Android kaynak projesi. Hedef cihaz: Redmi Note 8 / MIUI 12.5.x.

## Prototip özellikleri
- Android Call Screening rolü üzerinden gelen aramaları algılama.
- Rehberdeki numarayı kişi adıyla seslendirme.
- Rehberde olmayan numarayı yerel SQLite veritabanına ekleme.
- İlk aramada bilinmeyen numara uyarısı, sonraki aramalarda tekrar aradığına dair uyarı.
- Türkçe Android Text-to-Speech kullanımı.

## Önemli sınırlar
- Bu sürüm test edilmemiş prototiptir; APK çıktısı cihazda denenmeden hazır/kararlı kabul edilmemelidir.
- Arama tanıma rolü kullanıcı tarafından verilmelidir.
- MIUI pil yönetimi arka plan davranışını etkileyebilir.
- Türkçe çevrimdışı ses için telefonda Türkçe TTS ses paketi kurulu olmalıdır.
- Kurum numaraları listesi henüz eklenmemiştir. Numara taklidi mümkün olduğundan numara eşleşmesi arayanın gerçekten kurum olduğunu kanıtlamaz.
- Zil sesi seviyesini geçici değiştirme özelliği henüz uygulanmamıştır.
- Bu uygulama mevcut Hanife Teyze uygulamasından bağımsızdır.

## APK
GitHub Actions, her push işleminde debug APK üretip Actions Artifacts bölümüne yükler.
