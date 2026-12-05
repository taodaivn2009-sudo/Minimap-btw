# BTW Map System (Minecraft 1.6.4 / Better Than Wolves CE 3.1.1)

Hệ thống bản đồ **tách 2 mod độc lập** viết cho **Legacy Fabric (Minecraft 1.6.4)** và **Better Than Wolves Community Edition 3.1.1**, tương thích tốt với OpenGL Desktop lẫn OpenGL ES / GL4ES (PojavLauncher, FoldCraft...).

---

## 1. Hai file `.jar` đầu ra & Cách cài đặt

| File `.jar` | Cài ở đâu | Tác dụng |
|---|---|---|
| `btw-map-server-<version>.jar` | Thư mục `mods/` của **Server** (tùy chọn) | Đồng bộ tọa độ người chơi toàn bản đồ theo từng Dimension qua cơ chế bắt tay Opt-in (`Packet250CustomPayload`). **Người chơi không cài mod client vẫn vào server bình thường.** |
| `btw-map-client-<version>.jar` | Thư mục `mods/` của **Client** | Minimap vuông, Bản đồ lớn (pan/zoom), lưu dữ liệu Region `512x512` xuống ổ cứng, chấm định vị người chơi. Chạy độc lập được cả **Singleplayer** lẫn **Multiplayer** (tự động đồng bộ toàn bản đồ nếu server có cài `btw-map-server`). |

> Lưu ý: Không cần cài `btw-map-server` trên client, và không cần cài `btw-map-client` trên Dedicated Server.

---

## 2. Danh sách phím mặc định

Tất cả phím tắt đều được đăng ký trực tiếp vào **Options → Controls** và có thể tùy chỉnh tự do (tự lưu vào `options.txt`). Phím chỉ hoạt động khi không mở khung chat/GUI (`mc.currentScreen == null`), trừ phím đóng khi đang ở màn hình Bản đồ lớn.

| Phím mặc định | Tên trong Controls | Chức năng |
|---|---|---|
| `N` | `BTW Map: Toggle Minimap` | Bật / tắt Minimap góc màn hình |
| `P` | `BTW Map: Toggle Players` | Bật / tắt chấm định vị người chơi khác |
| `M` | `BTW Map: World Map` | Mở / đóng màn hình Bản đồ lớn |

**Điều khiển trong màn hình Bản đồ lớn:**
- **Kéo chuột trái** hoặc **WASD / Phím mũi tên**: Di chuyển (pan) bản đồ
- **Cuộn chuột** hoặc `+` / `-`: Phóng to / thu nhỏ mượt mà (`0.125x` – `8.0x`)
- **C** hoặc **Space** hoặc nút **Center**: Quay về vị trí bản thân
- **ESC** hoặc phím **M**: Đóng bản đồ lớn

---

## 3. Vị trí file cấu hình & Dữ liệu bản đồ

- **Config Server:** `config/btw-map-server.properties`
  - `configVersion=1`
  - `enableCoordinateSync=true`
  - `syncIntervalTicks=20` (mặc định 1 giây / 20 tick)
  - `maxPlayersPerPacket=128`
  - `debugLogging=false`
- **Config Client:** `config/btw-map-client.properties`
  - `configVersion=1`
  - `minimapEnabled=true`
  - `showPlayerDots=true`
  - `showCoordinates=true`
  - `showPlayerNamesOnWorldMap=true`
  - `minimapSize=112`, `minimapMargin=8`, `minimapZoom=1.0`
  - `scanColumnsPerTick=48` (ngân sách quét block mỗi tick để giữ FPS ổn định)
  - `regionTextureCacheCapacity=16` (giới hạn LRU VRAM cache)
  - `regionDataCacheCapacity=32` (giới hạn LRU RAM cache)
- **Dữ liệu Region `512x512` (nén GZIP):**
  - `<gameDir>/btw-map-data/sp_<TenWorld>/dim_<DimensionID>/r.<rx>.<rz>.btwmap`
  - `<gameDir>/btw-map-data/mp_<ServerIP>/dim_<DimensionID>/r.<rx>.<rz>.btwmap`

---

## 4. Hướng dẫn tự build cục bộ & GitHub Actions

### Build cục bộ (yêu cầu Java 17)
```bash
chmod +x ./gradlew ./install.sh
./gradlew prepareBtwDev
./gradlew build
```
Hai file `.jar` remapped dùng trực tiếp cho thư mục `mods/` sẽ nằm tại:
- `btw-map-server/build/libs/btw-map-server-1.0.0.jar`
- `btw-map-client/build/libs/btw-map-client-1.0.0.jar`

### Build tự động trên GitHub Actions
Workflow `.github/workflows/build.yml` tự động chạy khi `push` lên nhánh `main` hoặc kích hoạt thủ công (`workflow_dispatch`), tạo sẵn **2 artifact riêng biệt** (`btw-map-server` và `btw-map-client`). Khi push tag dạng `v*` (ví dụ `v1.0.0`), workflow tự tạo GitHub Release đính kèm sẵn cả 2 file `.jar`.

---

## 5. Cấu trúc thư mục mã nguồn

```text
.
├── .github/workflows/build.yml        # CI/CD tự động build 2 file .jar & tạo Release theo tag v*
├── build.gradle                       # Cấu hình Gradle multi-project + BTW CE 3.1.1 JarReplacer
├── settings.gradle                    # Khai báo 2 module btw-map-server và btw-map-client
├── gradle.properties                  # Phiên bản MC 1.6.4, BTW CE 3.1.1, mappings 1.0.3, loader 0.18.4
├── btw-map-server/
│   └── src/main/java/com/btwmap/server/
│       ├── BtwMapServerMod.java       # Entrypoint ModInitializer thuần (không ép addon phía client)
│       ├── config/                    # ServerMapConfig (configVersion + syncIntervalTicks)
│       ├── network/                   # ProtocolConstants (PROTOCOL_VERSION) & PlayerTrackerManager
│       └── mixin/                     # MinecraftServerMixin, NetServerHandlerMixin, ServerConfigurationManagerMixin
└── btw-map-client/
    └── src/main/java/com/btwmap/client/
        ├── BtwMapClientMod.java       # Entrypoint ClientModInitializer
        ├── config/                    # ClientMapConfig (tự lưu trạng thái bật/tắt)
        ├── input/                     # MapKeyBindings (đăng ký vào Options -> Controls)
        ├── network/                   # ClientProtocolConstants, TrackedPlayer, ClientNetworkManager
        ├── scanner/                   # BlockColorResolver (vanilla + BTW fallback) & BudgetedChunkScanner
        ├── storage/                   # RegionKey, RegionData, RegionFileIO, WorldContextResolver, RegionStorageManager, RegionTextureCache (LRU)
        ├── render/                    # MinimapRenderer (GL11/Tessellator) & WorldMapScreen (GuiScreen pan/zoom)
        └── mixin/                     # GameSettingsMixin, GuiIngameMixin, MinecraftAccessor, MinecraftMixin, NetClientHandlerMixin
```
