# BTW Map System (Minecraft 1.6.4 / BTW CE 3.1.1 — Tối ưu Mali-G68 / GL4ES)

Hệ thống bản đồ **tách 2 mod độc lập** cho **Legacy Fabric (Minecraft 1.6.4)** và **Better Than Wolves Community Edition 3.1.1**, được thiết kế tối ưu cứng cho GPU di động **ARM Mali-G68 (OpenGL ES / GL4ES)** (PojavLauncher, FoldCraft...) lẫn OpenGL Desktop.

---

## 1. Hai file `.jar` đầu ra & Cách cài đặt

| File `.jar` | Cài ở đâu | Tác dụng |
|---|---|---|
| `btw-map-server-<version>.jar` | Thư mục `mods/` của **Server** (tùy chọn) | Đồng bộ tọa độ **người chơi** toàn bản đồ theo từng Dimension qua bắt tay Opt-in (`Packet250CustomPayload`). **Người chơi không cài mod client vẫn vào server bình thường.** Không đồng bộ động vật/mob từ server. |
| `btw-map-client-<version>.jar` | Thư mục `mods/` của **Client** | Minimap vuông (Mặt đất + Bản đồ dưới hang), Bản đồ lớn (pan/zoom), lưu Region `512x512` xuống ổ cứng, chấm định vị người chơi + chấm định vị động vật (client-only). Chạy độc lập được cả **Singleplayer** lẫn **Multiplayer**. |

> Lưu ý: Không cần cài `btw-map-server` trên client và không cần cài `btw-map-client` trên Dedicated Server.

---

## 2. Danh sách 5 phím tắt mặc định

Cả 5 phím được đăng ký trực tiếp vào **Options → Controls** và tự lưu vào `options.txt`. Phím chỉ kích hoạt khi `mc.currentScreen == null` (không bị kích hoạt nhầm khi gõ chat), trừ phím đóng khi đang ở màn hình Bản đồ lớn.

| Phím mặc định | Tên trong Options → Controls | Chức năng |
|---|---|---|
| `N` | `BTW Map: Toggle Minimap` | Bật / tắt Minimap góc màn hình |
| `P` | `BTW Map: Toggle Players` | Bật / tắt chấm định vị người chơi khác (vàng = server sync, xanh lam = tầm gần) |
| `O` | `BTW Map: Toggle Animals` | Bật / tắt chấm định vị động vật thụ động (xanh lá, lọc `EntityAnimal`, bỏ qua quái/dơi/item) |
| `C` | `BTW Map: Cave Mode` | Chuyển vòng chế độ Bản đồ dưới hang: `AUTO` → `ON` → `OFF` |
| `M` | `BTW Map: World Map` | Mở / đóng màn hình Bản đồ lớn |

**Điều khiển trong màn hình Bản đồ lớn:**
- **Kéo chuột trái** hoặc **WASD / Mũi tên**: Di chuyển (pan) bản đồ
- **Cuộn chuột** hoặc nút `+` / `-`: Phóng to / thu nhỏ mượt mà (`0.125x` – `8.0x`)
- **Space** hoặc nút **Center**: Quay về vị trí bản thân
- **ESC** hoặc phím **M**: Đóng bản đồ lớn (tự động giải phóng ngay toàn bộ VRAM texture tile)

---

## 3. Cách sử dụng Bản đồ dưới hang (Cave Mode)

- Chỉ áp dụng cho **Minimap** bằng bộ đệm pixel thời gian thực riêng (`128x128`), **tuyệt đối không ghi đè** vào dữ liệu mặt đất lưu đĩa của Bản đồ lớn.
- **`AUTO` (mặc định):** Tự chuyển sang chế độ hang khi xuống dưới trần block đặc kín (bỏ qua lá cây, kính, đuốc, hàng rào, dây leo... và dùng bộ đệm chống nhấp nháy theo số tick nên không bị chớp khi đi dưới tán cây). Tự bật ở Nether.
- **`ON`:** Luôn hiển thị lớp cắt dưới hang quanh cao độ `playerY`.
- **`OFF`:** Luôn hiển thị bản đồ mặt đất.
- **Tô bóng độ sâu (Depth Shading):** Vùng đá đặc không có hang tô đen đậm; sàn hang sáng hơn khi cao hơn người chơi và tối dần khi sâu hơn người chơi để nhìn rõ đường hầm, ngã rẽ và vực sâu mà không cần shader.

---

## 4. Tham số tinh chỉnh hiệu năng (Mali-G68 / GL4ES) trong file Config

### Config Client: `config/btw-map-client.properties`
| Tham số | Mặc định | Ý nghĩa |
|---|---|---|
| `configVersion` | `2` | Phiên bản cấu hình phục vụ tự động nâng cấp |
| `minimapEnabled` | `true` | Trạng thái bật/tắt Minimap (tự lưu) |
| `showPlayerDots` | `true` | Trạng thái bật/tắt chấm người chơi (tự lưu) |
| `showAnimalDots` | `true` | Trạng thái bật/tắt chấm động vật (tự lưu) |
| `caveMode` | `AUTO` | Chế độ hang (`AUTO`, `ON`, `OFF`) (tự lưu) |
| `surfaceScanColumnsPerTick` | `24` | Số cột mặt đất tối đa quét mỗi tick (khuyên dùng `16–32`) |
| `caveScanColumnsPerTick` | `12` | Số cột hang tối đa quét mỗi tick (khuyên dùng `8–16`) |
| `caveScanRangeAbove` | `6` | Biên độ quét phía trên `playerY` (`playerY + 6`) |
| `caveScanRangeBelow` | `8` | Biên độ quét phía dưới `playerY` (`playerY - 8`) |
| `minimapUploadIntervalTicks` | `3` | Giãn cách tối thiểu giữa các lần `glTexSubImage2D` (`2–4` tick) |
| `entityCacheIntervalTicks` | `6` | Chu kỳ quét `world.loadedEntityList` theo tick (`5–10` tick) |
| `regionTextureCacheCapacity` | `20` | Giới hạn số tile `512x512` tối đa trong VRAM LRU (`16–25`) |
| `regionDataCacheCapacity` | `32` | Giới hạn số vùng `512x512` tối đa trong RAM LRU |

### Config Server: `config/btw-map-server.properties`
- `configVersion=1`, `enableCoordinateSync=true`, `syncIntervalTicks=20` (mặc định 1 giây), `maxPlayersPerPacket=128`, `debugLogging=false`.

### Dữ liệu Region `512x512` (nén GZIP, ghi atomic)
- `<gameDir>/btw-map-data/sp_<TenWorld>/dim_<DimensionID>/r.<rx>.<rz>.btwmap`
- `<gameDir>/btw-map-data/mp_<ServerIP>/dim_<DimensionID>/r.<rx>.<rz>.btwmap`

---

## 5. Build cục bộ & GitHub Actions

```bash
chmod +x ./gradlew ./install.sh
./gradlew prepareBtwDev
./gradlew build
```
Hai file `.jar` remapped dùng trực tiếp trong `mods/`:
- `btw-map-server/build/libs/btw-map-server-1.0.0.jar`
- `btw-map-client/build/libs/btw-map-client-1.0.0.jar`

Workflow `.github/workflows/build.yml` chạy tự động khi `push` lên `main` hoặc chạy tay (`workflow_dispatch`), tải lên 2 artifact `.jar` riêng biệt (`btw-map-server` và `btw-map-client`), và tự tạo GitHub Release đính kèm cả 2 file khi push tag `v*`.

---

## 6. Cấu trúc module mã nguồn

```text
.
├── .github/workflows/build.yml        # CI/CD Java 17 tự build 2 .jar & Release theo tag v*
├── build.gradle                       # Gradle 8.6 multi-project + BTW CE 3.1.1 JarReplacer
├── settings.gradle                    # 2 module độc lập: btw-map-server & btw-map-client
├── gradle.properties                  # MC 1.6.4, BTW CE 3.1.1, mappings 1.0.3, loader 0.18.4
├── btw-map-server/
│   └── src/main/java/com/btwmap/server/
│       ├── BtwMapServerMod.java       # ModInitializer thuần (không ép addon client, zero GL/client class)
│       ├── config/                    # ServerMapConfig (configVersion + syncIntervalTicks)
│       ├── network/                   # ProtocolConstants (PROTOCOL_VERSION) & PlayerTrackerManager
│       └── mixin/                     # MinecraftServerMixin, NetServerHandlerMixin, ServerConfigurationManagerMixin
└── btw-map-client/
    └── src/main/java/com/btwmap/client/
        ├── BtwMapClientMod.java       # ClientModInitializer
        ├── config/                    # CaveMode & ClientMapConfig (đầy đủ tham số hiệu năng Mali-G68)
        ├── input/                     # MapKeyBindings (5 phím trong Options -> Controls)
        ├── network/                   # ClientProtocolConstants, TrackedPlayer, ClientNetworkManager
        ├── scanner/                   # BlockColorResolver, BudgetedChunkScanner, CaveMapScanner, EntityRadarCache
        ├── storage/                   # RegionKey, RegionData, RegionFileIO, WorldContextResolver, RegionStorageManager, RegionTextureCache
        ├── render/                    # MapGlTexture (glTexSubImage2D + reusable ByteBuffer), MinimapRenderer, WorldMapScreen
        └── mixin/                     # GameSettingsMixin, GuiIngameMixin, MinecraftAccessor, MinecraftMixin, NetClientHandlerMixin
```
