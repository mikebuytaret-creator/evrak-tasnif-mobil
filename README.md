# OmniExplorer Mobil (Native Android — Kotlin + Jetpack Compose)

Masaüstü **OmniExplorer** uygulamasından tamamen bağımsız, saf Android (Kotlin + Jetpack Compose + Material 3) belge kasası ve eşleşme uygulamasıdır.

## Öne Çıkan Özellikler

1. **İzole Uygulama Klasörü (Offline-First):**
   - Telefon galerisini (`DCIM`) **asla** taramaz; `READ_MEDIA_IMAGES` izni dahi istemez.
   - Tüm dosyalar uygulamanın kendi özel `OmniVault/` klasöründe tutulur.
   - Açılışta yalnızca bu uygulama için taradığınız, çektiğiniz veya içe aktardığınız belgeleri görürsünüz.

2. **Belge Tarama, Özel Kamera ve Seçici İçe Aktarma:**
   - **Belge Tara (PDF):** Google ML Kit Document Scanner ile otomatik kenar algılama, perspektif düzeltme, gölge temizleme ve çoklu sayfa PDF üretimi.
   - **Kamera (Özel Kasa):** Doğrudan uygulamanın kendi klasörüne kaydeder (galeriye düşmez).
   - **Galeriden Seç:** Android Photo Picker ile yalnızca seçtiğiniz fotoğrafları kasaya kopyalar.
   - **PDF / Dosya İçe Aktar:** Storage Access Framework ile PDF ve diğer belgeleri kasaya kopyalar.

3. **Masaüstü ile Birebir Aynı Veri Modeli (`.workspace_meta.json`):**
   - Klasör hiyerarşisi, açıklamalar/notlar, dosya parmak izleri (`<boyut>-<md5-ilk-8KB>`) ve Türkçe çeviri kayıtları masaüstü OmniExplorer ile birebir aynı formattadır.
   - Her dosya kartının altında masaüstündeki gibi açılır-kapanır (akordeon) not kutusu bulunur.
   - Türkçe karakter duyarlı yerel arama (dosya adı, klasör, açıklama, çeviri).

4. **Yerel PDF & Görsel Okuyucu:**
   - Yerleşik Android `PdfRenderer` ile WebView kısıtı olmadan keskin çoklu sayfa PDF görüntüleme ve pinch-to-zoom.
   - Görsellerde yakınlaştırma, kaydırma ve 90° döndürme.
   - Masaüstünde Gemini ile yapılmış Türkçe çeviri varsa ayrı **TR Çeviri** sekmesinde özet, önemli bilgiler ve tam metin.

5. **Wi-Fi Üzerinden Masaüstü Eşleşme (Masaüstü Koduna Dokunmadan):**
   - Masaüstü OmniExplorer'daki **"Telefona Bağlan"** ekranındaki QR kodu doğrudan tarayabilir veya IP + PIN ile bağlanabilirsiniz.
   - **PC'den İndir:** Bilgisayar klasörlerini telefonda gezip istediğiniz belgeleri (açıklama ve TR çevirileriyle birlikte) mobil kasaya indirin.
   - **Notları Eşitle:** Mevcut ortak dosyaların açıklama ve çeviri bilgilerini tekrar indirmeden güncelleyin.
   - **PC'ye Gönder:** Mobilde taradığınız/notladığınız belgeleri bilgisayardaki hedef klasöre (varsayılan: `telefondan indirilenler`) gönderin.

## GitHub Actions ile APK Oluşturma

1. Bu `evrak-takip-android` klasörünün içeriğini GitHub'da **yeni ve bağımsız bir repository**'ye yükleyin (`git init`, `git add .`, `git commit`, `git push`).
2. GitHub'da **Actions** sekmesine girin; **`Build Android APK`** workflow'u otomatik olarak çalışır.
3. İşlem bitince sayfanın altındaki **Artifacts → `OmniExplorer-Mobile-APK`** bağlantısından `OmniExplorer-Mobile-debug.apk` dosyasını indirip telefonunuza kurabilirsiniz.
4. `v1.0.0` gibi bir git tag push ederseniz APK otomatik olarak **Releases** sayfasına da eklenir.

## Proje Yapısı

```
evrak-takip-android/
├── .github/workflows/build-apk.yml   # Otomatik GitHub Actions APK derlemesi
├── gradle/libs.versions.toml         # Sürüm kataloğu (AGP 8.7.3, Kotlin 2.0.21, Compose BOM)
└── app/src/main/java/com/omniexplorer/mobile/
    ├── MainActivity.kt
    ├── OmniExplorerApp.kt
    ├── data/
    │   ├── model/WorkspaceModels.kt
    │   ├── local/
    │   │   ├── MetadataManager.kt     # .workspace_meta.json (MD5 ilk-8KB parmak izi uyumlu)
    │   │   ├── VaultStorageManager.kt # İzole OmniVault klasörü & Türkçe arama
    │   │   └── SyncPreferences.kt
    │   └── remote/DesktopSyncClient.kt # Desktop Express Wi-Fi API istemcisi
    └── ui/
        ├── theme/
        ├── viewmodel/VaultViewModel.kt
        ├── components/ (FileItemCard, Dialogs)
        └── screens/ (VaultScreen, DocumentViewerScreen, DesktopSyncScreen)
```
