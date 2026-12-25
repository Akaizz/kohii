# Review: tech debt và hiệu năng

Phạm vi: `kohii-core`, `kohii-exoplayer`, hai app sample, cấu hình build và CI, trên nhánh `media3`
(Media3 1.11.2; đã bỏ `kohii-androidx`, `kohii-ads`, `kohii-experiments`).

Mức ưu tiên: **P0** là lỗi hoặc thứ đang hỏng, **P1** nên làm sớm, **P2** dọn dẹp khi có thời gian.

Những gì đã xử lý được ghi trong `CHANGELOG.md` và lịch sử git, không nhắc lại ở đây.

## 1. Rủi ro và lỗi trong code

### P1. Phiên bản Media3 của app phải trùng với bản Kohii được build

`KohiiExoPlayer` cài đặt `ExoPlayer` bằng delegation của Kotlin (`ExoPlayer by player`). Kotlin chỉ
sinh hàm chuyển tiếp cho các hàm có trong `ExoPlayer` **tại thời điểm build Kohii**. Nếu app dùng
Media3 mới hơn (Gradle luôn chọn bản cao nhất trong cả app), gọi một hàm mới thêm vào `ExoPlayer`
trên `KohiiExoPlayer` sẽ crash với `AbstractMethodError`.

Bằng chứng (đối chiếu mã nguồn `androidx/media`):

- Từ 1.4.1 lên 1.8.0, interface `Player` không thêm hàm nào (chỉ xóa 8 hàm deprecated), nhưng
  `ExoPlayer` thêm 5 hàm abstract: `setScrubbingModeEnabled`, `isScrubbingModeEnabled`,
  `setScrubbingModeParameters`, `getScrubbingModeParameters`, `getShuffleOrder`.
- `PlayerControlView` bản 1.8.0, trong `updateProgress()`, gọi `isScrubbingModeEnabled()` qua
  reflection lên mọi player là `ExoPlayer`: màn nào hiện thanh điều khiển sẽ crash nếu
  `KohiiExoPlayer` được build với Media3 cũ hơn.
- Từ 1.10.1 lên 1.11.2, `ExoPlayer` thêm 1 hàm abstract: `setEnforceAdPlaybackOnTimelineRefresh`.
  `PlayerView` và `PlayerControlView` không đổi giữa hai bản này nên không gọi hàm đó.

Chiều ngược lại cũng cần kiểm tra mỗi lần nâng Media3: nếu một hàm abstract được đổi thành hàm default
của Java, delegation của Kotlin sẽ ngừng chuyển tiếp nó mà build vẫn qua. Đã gặp với
`Player.getAudioSessionId` (1.10) và `MediaSource.prepareSource` (1.11). Dấu hiệu nhận biết là hàm đó
biến mất khỏi file `.api` sau khi chạy `apiDump`.

**Không bỏ được `KohiiExoPlayer`, cũng không nên đổi nó sang `ForwardingPlayer`**: client tạo
trực tiếp `KohiiExoPlayer(...)` trong `PlayerPool` riêng và kiểm tra `player is ExoPlayer` (để trả
`AudioAttributes` về mặc định khi reset). Đổi sang `ForwardingPlayer` sẽ làm kiểm tra đó âm thầm sai.

Cách xử lý: quy định nâng Media3 ở Kohii và app cùng lúc (Kohii hiện dùng 1.11.2). App nên khai báo
mọi module Media3 (kể cả `media3-datasource-okhttp`, `media3-exoplayer-hls`) bằng cùng một biến
version.

### P2. `HybridMediaItem` không còn tác dụng

Nó được thiết kế để app đưa vào một `MediaSource` dựng sẵn: `DefaultMediaSourceFactoryProvider`
kiểm tra `media is HybridMediaItem` và dùng thẳng `media.mediaSource`. Commit `fdbb72d` (nâng
ExoPlayer 2.14) đã xóa provider đó, nên từ đó `MediaSource` truyền vào bị bỏ qua. Class này còn cài
đặt lại interface `MediaSource`, nên có cùng rủi ro lệch phiên bản như trên. Nên deprecate rồi xóa.

### P2. `PlaybackInfo` là data class có thể thay đổi nhưng được chia sẻ

`PlaybackInfo` có `var resumeWindow`, `var resumePosition`. Getter `playbackInfo` của bridge có thể
trả về chính object nội bộ, `seekTo()` sửa trực tiếp object nhận được, và khi restore object lấy từ
`Master.playbackInfoStore` được gán thẳng làm trạng thái bridge. Chưa thấy lỗi cụ thể. Đổi sang
`val` + `copy()` là thay đổi API, nên gộp vào lần tăng version lớn.

### P2. `Playback.Token` giữ tham chiếu tới `Rect` dùng lại

`Playback.updateToken()` truyền `tmpRect` (field dùng lại) vào `Token`, nên token cũ bị thay đổi ở
lần refresh sau. Bên trong Kohii chỉ đọc token mới nhất, nhưng `Token` được đưa ra ngoài qua
`TokenUpdateListener`.

## 2. Hiệu năng

### P2. Pool ExoPlayer không được dọn khi thiếu bộ nhớ

`Master` nhận `onTrimMemory` nhưng chỉ dùng để đổi `MemoryMode`; player rảnh trong pool chỉ được hủy
khi không còn Playable nào. Nên giải phóng player rảnh khi `onLowMemory`. Không nên dọn ở
`TRIM_MEMORY_UI_HIDDEN` (mỗi lần chuyển app), vì khi quay lại phải tạo lại player.

Kích thước pool (`max(SDK_INT / 6, số nhân CPU)`) **không phải vấn đề**: pool chỉ giữ tối đa số
player từng chạy cùng lúc, player rảnh đã `stop()` nên decoder đã được giải phóng. Giảm pool quá nhỏ
còn làm player bị tạo lại liên tục khi scroll. Có thể cho cấu hình `poolSize` qua `ExoPlayerConfig`
(hiện `createKohii(context, config)` luôn dùng mặc định).

### P2. `MemoryMode.LOW` không còn được kích hoạt trên Android 14+

`Master.preferredMemoryMode()` chuyển sang `LOW` khi `trimMemoryLevel >= TRIM_MEMORY_RUNNING_LOW`.
Hằng số này bị deprecated từ API 34 và hệ thống không còn gửi các mức `TRIM_MEMORY_RUNNING_*` cho
app. Cần dựa vào tín hiệu khác (ví dụ `onLowMemory`, `ActivityManager.isLowRamDevice()`).

### P2. Refresh bị hoãn trong lúc scroll

`Group.onRefresh()` xóa message cũ rồi hẹn lại sau khoảng 33 ms mỗi lần có sự kiện scroll, nên khi
fling liên tục refresh chỉ chạy khi scroll chậm lại. Đây là đánh đổi có chủ ý (không khởi động video
khi lướt nhanh). Chỉ nên đổi sang throttle nếu đo thấy video bắt đầu chậm.

### P2. Cấp phát bộ nhớ trên đường refresh

`Group.refresh()` (`flatMap`, các set tạm, `groupBy`), `Manager.refreshPlaybackStates()` (duyệt
`playbacks` 3 lần), `Manager.splitPlaybacks()` (`groupBy`, sort), `Playback.updateToken()` (`Rect()`
mới mỗi lần). Mỗi chỗ nhỏ nhưng chạy liên tục khi scroll. Chỉ nên tối ưu khi đo thấy cần.

### P2. `Master.playbackInfoStore` không giới hạn kích thước

Với Playable có tag, `PlaybackInfo` chỉ bị xóa khi được restore. Feed rất dài sẽ làm map này lớn dần.
Nên dùng `LruCache`.

## 3. Tech debt trong code

- **P1. Thư viện tự hiện Toast**: `PlayerViewBridge.onTracksChanged()` luôn hiện `Toast` khi video
  hoặc audio có track không hỗ trợ, app không tắt được. (Toast khi lỗi decoder chỉ hiện nếu không có
  `ErrorListener`; `Playback` luôn được đăng ký nên thực tế hiếm khi hiện.) Nên báo qua listener để
  app quyết định; đây là thay đổi hành vi, cần ghi CHANGELOG.
- **P2. `playbackParams` không bao giờ thay đổi**: `PlayerViewBridge.playbackParams` luôn là
  `PlaybackParameters.DEFAULT`, không có cách đặt tốc độ phát qua Kohii.
- **P2. Code comment còn sót**: `ControlDispatcher` (đã bị xóa khỏi ExoPlayer từ 2.16) trong
  `PlayerViewPlayable` và một số màn sample; logic 1.1.x trong `Bucket.selectByOrientation`.
- **P2. API deprecated còn public**: `PlayerEventListener`, các hằng số trong `Common`
  (`REPEAT_MODE_*`, `STATE_*`), các type alias `StyledPlayerView*`. Có thể xóa ở lần tăng version lớn.
- **P2. Ít test**: chỉ có `PlayerPoolTest` và `RemoveBindingTest` (`removeBucket`,
  `Engine.cancel`). Logic chọn video (`Manager.splitPlaybacks`, `Bucket.selectByOrientation`) và vòng
  đời `Playable` chưa có test.

## 4. Build, CI và phát hành

- **P1. Chuyển app sang bản JitPack**: JitPack đã build thành công 2 thư viện
  (`com.github.Akaizz.kohii:kohii-core`/`kohii-exoplayer`, cấu hình trong `jitpack.yml`). Còn lại:
  đổi app từ `im.ene.kohii:*:1.4.0.2017001` (bản gốc, ExoPlayer 2.17.1) sang bản này, sửa
  `FeedVideoPlayerInitializer` sang Media3, rồi bỏ các dependency `com.google.android.exoplayer:*:2.17.1`
  nếu không còn chỗ nào dùng.
- **P2. Jetifier vẫn bật** (`android.enableJetifier=true`) dù có thể không còn thư viện support cũ;
  làm build chậm. Kiểm tra bằng `./gradlew checkJetifier` rồi tắt.
- **P2. Version phải sửa tay ở hai nơi**: `VERSION_NAME` trong `gradle.properties` và `release-name`
  trong `libs.versions.toml` (hiện cùng là 2.1.0). Bản JitPack lấy version từ git tag.
- **P2. Javadoc bị tắt** ở `kohii-core`, và lint tắt `RestrictedApi`, `VisibleForTests`,
  `UnusedResources`, `UnusedIds` ở mọi module.
- **P2. `.github/FUNDING.yml`** trỏ tới tài khoản tác giả gốc.
- **P2. Sample target SDK 36**: từ Android 15 app bắt buộc edge-to-edge (Android 16 bỏ luôn cách tắt),
  giao diện sample có thể bị thanh hệ thống che.

## 5. Thứ tự đề xuất

1. Chuyển app sang bản JitPack.
2. Bỏ Toast tự hiện trong `PlayerViewBridge`.
3. Dọn pool khi thiếu bộ nhớ, sửa `MemoryMode.LOW` trên Android 14+.
4. Viết test cho logic chọn video trước khi tối ưu đường refresh.
5. Dọn code chết, API deprecated.
