# Backtalk Mimari Rehberi

Bu belge, projeye yeni katılan geliştiriciler ve yapay zekâ asistanları için kısa bir yön haritasıdır.
Amaç: kodu değiştirmeden önce nereye bakacağını bilmek.

## 1. Tek Bakışta

- **Ne:** Tamamen cihazda çalışan, kendinle sohbet arayüzüne sahip günlük/not uygulaması.
- **Platform:** Android. Kotlin + Jetpack Compose (Material 3).
- **Paket:** `off.kys.backtalk`. Sürüm 0.4.1 (versionCode 41).
- **SDK:** `minSdk 23`, `compileSdk/targetSdk 37`, Java 17.
- **Tatlar (flavor):** `github` ve `fdroid`. Fark `BuildConfig.IS_FDROID`.
- **İlkeler:** Tek zaman çizelgesi, hızlı yakalama, sunucusuz gizlilik. Ayrıntı: `PHILOSOPHY.md`.
  - Mesajlar oluşturulduktan 1 saat sonra kilitlenir (`Constants.MESSAGE_EDIT_DELETE_WINDOW`).

## 2. Mimari Özet

Temiz MVVM: `presentation` -> `domain` -> `data`.

```
UI (Composable)
   |  olay (event)
   v
ViewModel  -- StateFlow -->  UI state
   |  use case cagrisi
   v
UseCase  (domain/use_case, use_case_bundle)
   |  arayuz (domain/repository)
   v
RepositoryImpl  (data/repository)
   |  DAO
   v
Room DB / dosyalar / SharedPreferences
```

Kurallar:
- UI, veritabanına ve dosya sistemine doğrudan erişmez.
- ViewModel iş mantığını use case'lere devreder. Durum tek bir `StateFlow` içinde tutulur.
- UI'a giden her durum `presentation/state/...` altındaki immutable state sınıflarındadır.
- Kullanıcı eylemleri `presentation/event/...` altındaki sealed event sınıfları ile gelir.
- Bağımlılıklar Koin ile enjekte edilir. Kayıt yeri: `di/Module.kt`.

## 3. Klasör Yapısı

`app/src/main/java/off/kys/backtalk/` altında:

| Klasör | Ne var |
|---|---|
| `App.kt` | Application girişi. Koin başlatır, Coil yükleyicisi kurar, çökme yakalayıcı ekler. |
| `di/` | Koin modülleri (database, repository, use case, view model, sistem). |
| `data/local/` | Room: entity'ler, DAO'lar, `MessagesDatabase`, migration'lar, `Converters`. |
| `data/repository/` | Repository arayüzlerinin uygulamaları (mesaj, kişi, yedek, senkron, medya, changelog). |
| `data/worker/` | WorkManager işleri: `AutoExportWorker`, `ReminderWorker`, `UpdateWorker`. |
| `data/util/` | Kütüphane bilgileri gibi yardımcılar. |
| `domain/model/` | Saf veri modelleri (`Thread`, `MessageId`, `BackupData`, ...). |
| `domain/repository/` | Repository arayüzleri. |
| `domain/use_case/` | Tek işlik use case'ler (`InsertMessage`, `TogglePinMessage`, ...). |
| `domain/use_case_bundle/` | ViewModel'e toplu verilen use case grupları (`MessagesUseCases`, `BackupUseCases`). |
| `plugin/` | Lua (LuaJ) tabanlı görünüm modu altyapısı: `model/` (manifest ve görünüm belgesi), `engine/` (kum havuzlu Lua çalıştırıcı, modül önbelleği, süre ölçümü), `registry/` (paket içe aktarma, etkin modlar, seçenek deposu), `mapper/` (mesaj DTO eşleme). |
| `presentation/activity/` | `MainActivity`, `MainView`, kilit ekranı, güncelleme diyaloğu, yaşam döngüsü. |
| `presentation/viewmodel/` | Ekran başına ViewModel'ler. |
| `presentation/screen/` | Ekranlar ve bileşenleri. Her ekran bir Voyager `Screen` sınıfıdır. |
| `presentation/state/`, `presentation/event/` | Ekran durumları ve olayları. |
| `presentation/theme/` | Renk, tipografi, tema. |
| `presentation/components/` | Genel bileşenler ve global durum bandı (`status_scaffold`). |
| `common/` | Tercihler (`BacktalkPreferences`), kilit, alarm, sabitler, dil/tarih biçimleri. |
| `sync/` | Yerel ağ üzerinden cihaz senkronu (NSD keşfi + socket). |
| `util/` | Ses kayıt/oynatma, medya, şifreleme, tarih biçimleme, WorkManager planlayıcı. |

## 4. Veri Katmanı

Veritabanı adı `msgs_db`, Room sürümü **10**. Üç tablo var (`MessagesDatabase`):

- `messages` -> `MessageEntity`: metin, zaman, yanıt, düzenleme, ses, medya, sabitleme, kişi (`personaId`).
- `scheduled_messages` -> `ScheduledMessageEntity`: ileri tarihli mesajlar; `personaId` alanı hatırlatıcı teslim edilince mesaja aktarılır (sürüm 9→10 geçişi bu alanı ekler).
- `personas` -> `PersonaEntity`: kullanıcının yerel kimlikleri (isim, kullanıcı adı, biyografi).

Önemli noktalar:
- Mesaj kimliği `MessageId` tipindedir. Yeni kayıt için `MessageId.generate()` kullanılır.
- Veritabanı şeması `app/schemas/` altına dışa aktarılır.
- Şema değişirse: Room sürümünü artır, yeni `MIGRATION_x_y` yaz, `di/Module.kt` içine ekle,
  `app/src/androidTest/.../MigrationTest.kt` testini güncelle.
- Medya dosyaları uygulamanın kendi klasöründe tutulur: `filesDir/media` (görsel), `filesDir/voice` (ses).
- Ayarlar `SharedPreferences` dosyası `backtalk_settings` içinde, `BacktalkPreferences` üzerinden okunur/yazılır.
  Yeni ayar için: `PreferenceItem` alanı ekle, `KEY_...` sabiti ekle, gerekirse dışa aktarılabilir tercihlere ekle.

## 5. Sunum Katmanı

- **Navigasyon:** Voyager. Ekranlar `Screen` sınıfıdır ve `navigator.push(...)` / `+=` ile açılır.
  Başlangıç ekranı: ilk açılışta `OnboardingScreen`, sonra `MessagesScreen` (`MainView.kt`).
- **Ana ekranlar ve geçişler:**
  - `MessagesScreen` -> `SettingsScreen`, `ThreadsScreen` (Feed), `RemindersScreen`, `StatisticsScreen`; üst çubuktaki menü etkin Lua görünüm modlarını da listeler ve `openViewMode` ile `ViewModeScreen` açar.
  - `ThreadsScreen` -> `PersonasScreen`, `ThreadDetailScreen`, `PersonaProfileScreen` (avatar/isim veya `@handle` bahsetmesi).
  - `ThreadDetailScreen` -> alt thread için `ThreadDetailScreen`, yanıt/başlık `@handle` bahsetmesi için `PersonaProfileScreen`.
  - `StatisticsScreen` -> "Top Threads" öğesine tıklayınca `ThreadDetailScreen`.
  - `SettingsScreen` -> `SyncScreen`, `PluginsScreen` (-> `PluginOptionsScreen`), `ChangelogScreen`, `LicenseScreen`, `OnboardingScreen`.
  - `CameraCaptureScreen` ve `ImagePreviewScreen` medya akışında açılır.
- **Görünüm modları:** `MessagesTopBar` menüsü `PluginRepository.enabledEntries()` sonucu listelenir; seçilen mod `ViewModeScreen` içinde Lua motoruyla belge olarak çizilir. Ayarlardaki `PluginsScreen` paket içe aktarma, sıralama, kaldırma ve seçenekleri yönetir.
- **ViewModel deseni:** `private val _uiState = MutableStateFlow(...)` + `val uiState: StateFlow<...>`.
  Olaylar tek bir `fun onEvent(event: XUiEvent)` içinde `when` ile işlenir.
  ViewModel `viewModelScope` içinde use case çağırır, sonucu state'e yazar.
- **InputBar:** Ana giriş çubuğu ayrı bir `InputBarViewModel` kullanır ve `MessagesViewModel`'e geri çağırmalarla
  bağlanır (`MessagesScreen.rememberInputBarViewModel`).
- **Global bildirim:** `status_scaffold` altındaki `StatusController` / `GlobalStatusHost` ile tüm ekranlarda
  ortak yükleme, bilgi ve hata bandı gösterilir.
- **Ekran düzeni:** `XScreen` ince sarmalayıcıdır; içerik ve bileşenler `components/` altındadır.
  Ağır hesaplama ve liste mantığını ViewModel'de tut.

### Yeni ekran ve akışlar

- **Persona profili (`PersonaProfileScreen(personaId)`):** `personaId == null` varsayılan "Sen" kimliğidir.
  Ekran `ThreadsViewModel` durumundan bu kişinin yazdığı tüm mesajları bulur; gönderileri (`repliedToId == null`) ve yanıtları (`repliedToId != null`) iki bölümde listeler.
  Üstte avatar, isim, `@handle`, biyografi ve gönderi/yanıt/toplam kartları (`StatCard`) vardır.
  Gönderi veya yanıta tıklanınca `ThreadDetailScreen(viewModel.getSubThread(message))` açılır; alıntılanan üst mesaj da aynı şekilde açılır.
  Profile `ThreadsScreen` ve `ThreadDetailScreen`'den gidilir: avatar/isim tıklaması `personaId` ile; metinlerdeki `@handle` bahsetmesi (`SmartText.onMentionClicked`) handle'ı büyük/küçük harf duyarsız eşleyerek açar. `@you` varsayılan profili açar, eşleşmeyen bir handle tıklaması bir şey yapmaz.
- **İstatistikten thread'e gitme:** `StatisticsViewModel.calculateTopThreads` mesajları gruplar ve en çok mesaj içeren 5 thread'i `ThreadStat` listesine (`threadId = kök mesaj id`) koyar.
  `StatisticsContent` "Top Threads" bölümünde `ThreadStatItem` tıklaması `onThreadClick(stat)` döndürür; `StatisticsScreen` `viewModel.getThread(stat.threadId)` (`buildThread`) ile thread'i kurar ve `ThreadDetailScreen`'e gider.
- **Hatırlatıcı ekleme:** `RemindersScreen` sağ alttaki "Hatırlatıcı ekle" düğmesi bir `AlertDialog` açar; metin girilir, onaylanınca `SchedulingStage.SelectingDate` ile tarih/saat seçicileri (`MessageSchedulingDialogs`) gösterilir.
  `onSchedule` -> `RemindersViewModel.addReminder(text, timestamp)` -> `MessagesUseCases.scheduleMessage` -> `ScheduleMessageUseCase`: satır `ScheduledMessageEntity` olarak kaydedilir, `AlarmScheduler` alarmı kurar, `AlarmReceiver` zamanı gelince mesajı `isReminder = true` ve `personaId` ile `messages` tablosuna taşır.
  Listede iptal düğmesi onay diyaloğu açar; `RemindersViewModel.cancelReminder(id)` -> `cancelScheduledMessage` satırı siler ve alarmı kaldırır.
- **Mesaj ekranındaki persona seçici:** `MessagesTopBar` başlığındaki avatar düğmesi persona menüsünü açar: "Sen" (`null`) ve kayıtlı personalar.
  Seçim `MessagesUiEvent.SelectPersona(id)` olayını yollar; `MessagesViewModel.selectPersona` `state.activePersonaId`'yi ve `BacktalkPreferences.activePersonaId` tercihini günceller.
  Bu seçim `MessagesViewModel.sendMessage`, medya/ses gönderimi ve zamanlanmış mesajlarda `personaId` olarak kullanılır; `ThreadsViewModel` ve `PersonasViewModel` aynı tercihi okur.
  Kişiler `PersonasScreen` / `PersonasViewModel` ile eklenir, düzenlenir ve silinir; silinen kişi etkin kimlikse tercih temizlenir ve mesajlarının `personaId` alanı `NULL` yapılır.
- **Yanıt akışı:** İki ayrı akış vardır:
  - *Mesaj ekranı:* Bir mesajın bağlam menüsünden "Yanıtla" `MessagesUiEvent.ReplyTo(message)` üretir; `MessagesUiState.replyingTo` dolar, `InputBar` üstünde `InputBarReplyHeader` hedef mesajı gösterir ve `InputBarViewModel` bu durumu izler. Gönderilen yeni mesaj `repliedToId = replyingTo.id` ile kaydedilir. Geri tuşu veya düzenlemeye başlama (`EditMessage`) yanıt hedefini temizler (`ReplyTo(null)`).
  - *Akış / thread ekranı:* `ThreadsScreen` gönderileri `ThreadsViewModel.uiState.threads` üzerinden listeler (sıralama: Yeni / Popüler = yanıt sayısı; kişi filtresi: Tümü / Sen / persona; metin veya `#etiket` araması). Yeni gönderi `CreatePostSheet` -> `ThreadsViewModel.createPost` ile `repliedToId = null` olarak kaydedilir. Bir gönderiye yanıt `ThreadDetailScreen` içinde verilir: yanıt düğmesi `replyTarget` mesajını seçer, `ThreadReplyComposer` hedefi `replyingTo` metniyle gösterir ve iptal düğmesi vardır; gönderim `ThreadsViewModel.replyToThread(parentId, text, personaId)` -> `InsertMessage` ile yeni mesajı `repliedToId` dolu olarak ekler, thread `state.threads` akışından yeniden kurulur. Alt yanıtlar `ThreadDetailContent` içinde girintili ve alıntılı gösterilir; herhangi bir mesaja yanıt verilerek zincir sürdürülebilir.

## 6. Arka Plan İşleri ve Sistem

- **WorkManager:** `WorkScheduler` ile planlanır. `AutoExportWorker` periyodik yedek alır,
  `ReminderWorker` hatırlatıcı üretir, `UpdateWorker` sürüm kontrolü yapar.
- **Zamanlanmış mesajlar:** `AlarmScheduler` + `AlarmReceiver`, cihaz açılınca `BootReceiver`.
- **Uygulama kilidi:** `AppLockManager`, `BiometricPromptManager`, `MainActivity` ve `LockView`.
- **Senkron:** `sync/` altında. Wi-Fi yerel ağında cihaz keşfi (`NsdHelper`) ve socket (`SyncSocketManager`).
  Eşleşmiş cihazlar `pairedDevicesJson` tercihinde saklanır.
- **Yedekleme / içe alma:** `BackupRepositoryImpl`, `ExportBackup`, `ImportBackup`. Şifreleme `CryptoUtils`.
- **Manifest izinleri:** internet, kamera, mikrofon, biyometrik, bildirim, tam alarm, wifi durumu.
  Yeni izin eklerken `AndroidManifest.xml` ve onboarding izin ekranını birlikte düşün.

## 7. Build ve Üretilen Dosyalar

- `buildSrc/` altında iki Gradle görevi var: `GenerateChangelogAssetTask` (`CHANGELOG.md` -> asset)
  ve `GenerateCaptionStringsAssetTask` (altyazı metinleri -> asset). `preBuild` bunlara bağlıdır.
- `app/src/main/assets/changelog.txt` ve `caption_strings.txt` üretilen çıktılardır; elle düzenleme.
- Yeni bağımlılık: `gradle/libs.versions.toml` içine sürüm ve kütüphane ekle, sonra `app/build.gradle.kts`.
- Kaynak dışı güncelleme: `CHANGELOG.md` değişince uygulama içi değişiklik günlüğü de güncellenir.
- `sort_strings.py` çeviri dizgilerini sıralamaya yardımcı olan yardımcı betiktir.

## 8. Testler

- Birim testleri: `app/src/test/java/off/kys/backtalk/`.
  Mevcutlar: `MessagesViewModelTest`, `ViewModeViewModelTest`, `PluginOptionsViewModelTest`, `BackupUseCasesTest`, `CheckAppUpdateTest`, `DateFormatterTest`, `CryptoUtilsTest`, `MessageIdTest`, `SyncDataTest`, `SearchAlgorithmTest` ve `plugin/` (motor, kayıt defteri, eşleme) ile `presentation/screen/viewmode/` (belge bileşenleri) testleri.
  Kullanılan araçlar: JUnit4, MockK, Mockito-Kotlin, Koin-test, coroutines-test, Robolectric, androidx-test-core.
- Enstrümantasyon testi: `app/src/androidTest/java/off/kys/backtalk/MigrationTest.kt` (Room migration).
- Çalıştırma:
  - Birim: `./gradlew test`
  - Migration: `./gradlew connectedAndroidTest` (cihaz/emülatör gerekir)

## 9. Değişiklik Yaparken Kısa Kontrol Listesi

1. İlgili ekranı ve ViewModel'ini bul (`presentation/screen`, `presentation/viewmodel`).
2. Yeni iş kuralı ise use case ekle ve `di/Module.kt` içine kaydet.
3. Veritabanına alan eklersen: entity, migration, sürüm artışı, `Module.kt`, migration testi.
4. Yeni ayar ise: `BacktalkPreferences`, `SettingsUiState` ve `SettingsScreen` bileşenleri.
5. Yeni metinleri `res/values/strings.xml` içine ekle. Tüm dilleri elle eklemek gerekmez; varsayılan dil gerekli.
6. Davranış doğru mu diye ilgili birim testini çalıştır (`./gradlew testDebugUnitTest --tests ...`).
7. Mimarî ilkelerle çelişiyorsan `PHILOSOPHY.md` ve `README.md` ile karşılaştır.

## 10. Hızlı Arama İpuçları

- Mesaj yazma akışı: `MessagesViewModel.sendMessage` -> `InsertMessage` -> `MessagesRepositoryImpl` -> `MessagesDao`.
- Zamanlanmış mesaj / hatırlatıcı: `RemindersViewModel.addReminder` -> `ScheduleMessageUseCase` -> `AlarmScheduler`; teslim `AlarmReceiver` içinde.
- Persona seçimi: `MessagesTopBar` -> `MessagesUiEvent.SelectPersona` -> `MessagesViewModel.selectPersona` -> `BacktalkPreferences.activePersonaId`.
- Persona profili: `PersonaProfileScreen`, veri `ThreadsViewModel.uiState.threads`; giriş noktaları `ThreadsScreen`, `ThreadDetailScreen`, `@handle` bağlantıları.
- İstatistik thread tıklaması: `StatisticsContent` (`ThreadStatItem`) -> `StatisticsScreen` -> `StatisticsViewModel.getThread` -> `ThreadDetailScreen`.
- Akış ve yanıtlar: `ThreadsScreen`, `ThreadDetailScreen`, `ThreadItem`, `ThreadDetailContent`, `ThreadReplyComposer`, `ThreadsViewModel`.
- Görünüm modları: `plugin/registry/PluginRepository`, `plugin/engine/`, `ViewModeScreen`, `presentation/screen/viewmode/components/`.
- Yedekleme: `ExportBackup` / `ImportBackup` -> `BackupRepositoryImpl`.
- Tema ve renk: `presentation/theme`, tercihler `BacktalkPreferences`.
- Metin biçimlendirme ve link algılama: `util/ComposeTextParser.kt`, `util/String.kt`, `SmartText` (`@handle` ve `#etiket` bağlantıları).
