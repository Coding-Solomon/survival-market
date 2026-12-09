from pathlib import Path
import hashlib
import json
import sys
import zipfile

ROOT = Path(__file__).resolve().parent
PROPERTIES = dict(
    line.split("=", 1)
    for line in (ROOT / "gradle.properties").read_text(encoding="utf-8").splitlines()
    if line and not line.startswith("#")
)
VERSION = PROPERTIES["version"]
JAR = ROOT / "build" / "libs" / f"survival-market-{VERSION}.jar"
BLOCKS = ["trading_board"]
REMOVED_BLOCKS = ["diamond_crafter", "miner_stall", "quarry_stall", "logger_stall", "pasture_stall"]
errors = []

if not JAR.is_file():
    print(f"缺少构建产物：{JAR}")
    sys.exit(1)

with zipfile.ZipFile(JAR) as archive:
    names = set(archive.namelist())
    try:
        fabric = json.loads(archive.read("fabric.mod.json").decode("utf-8"))
    except (KeyError, ValueError, UnicodeDecodeError) as exc:
        print(f"JAR 内的 fabric.mod.json 无效：{exc}")
        sys.exit(1)

    required = {
        "dev/shlomo/survivalmarket/SurvivalMarketMod.class",
        "dev/shlomo/survivalmarket/registry/ModItems.class",
        "dev/shlomo/survivalmarket/registry/ModBlocks.class",
        "dev/shlomo/survivalmarket/integration/IntegrationManager.class",
        "dev/shlomo/survivalmarket/integration/IntegrationCatalogAudit.class",
        "dev/shlomo/survivalmarket/integration/IntegrationCatalogReport.class",
        "dev/shlomo/survivalmarket/coin/CoinService.class",
        "dev/shlomo/survivalmarket/coin/CoinLedgerService.class",
        "dev/shlomo/survivalmarket/coin/CoinAuditService.class",
        "dev/shlomo/survivalmarket/storage/MarketState.class",
        "dev/shlomo/survivalmarket/storage/MarketStateStore.class",
        "dev/shlomo/survivalmarket/worldgen/GenerationService.class",
        "dev/shlomo/survivalmarket/worldgen/MinecraftGenerationBackend.class",
        "dev/shlomo/survivalmarket/worldgen/LegacyChestMigration.class",
        "dev/shlomo/survivalmarket/exploration/ExplorationLootPlanner.class",
        "dev/shlomo/survivalmarket/exploration/ExplorationLootService.class",
        "dev/shlomo/survivalmarket/worldgen/MarketLayout.class",
        "dev/shlomo/survivalmarket/config/MarketGenerationConfig.class",
        "dev/shlomo/survivalmarket/registry/ModEvents.class",
        "dev/shlomo/survivalmarket/stall/StallState.class",
        "dev/shlomo/survivalmarket/stall/StallRepository.class",
        "dev/shlomo/survivalmarket/stall/RevisionConflictException.class",
        "dev/shlomo/survivalmarket/product/ProductCatalog.class",
        "dev/shlomo/survivalmarket/product/ProductConfigLoader.class",
        "dev/shlomo/survivalmarket/product/MarketProductReloadListener.class",
        "dev/shlomo/survivalmarket/price/PriceService.class",
        "dev/shlomo/survivalmarket/gui/GuiCatalogService.class",
        "dev/shlomo/survivalmarket/gui/MarketMenu.class",
        "dev/shlomo/survivalmarket/gui/MarketMenus.class",
        "dev/shlomo/survivalmarket/gui/MarketCommands.class",
        "dev/shlomo/survivalmarket/gui/ProductSearch.class",
        "dev/shlomo/survivalmarket/progression/UnlockService.class",
        "dev/shlomo/survivalmarket/trade/TradeService.class",
        "dev/shlomo/survivalmarket/trade/TradeQuote.class",
        "dev/shlomo/survivalmarket/trade/TradeRequest.class",
        "dev/shlomo/survivalmarket/trade/TradeResult.class",
        "dev/shlomo/survivalmarket/trade/TradeFailure.class",
        "dev/shlomo/survivalmarket/trade/TradeJournalEntry.class",
        "dev/shlomo/survivalmarket/trade/ItemService.class",
        "dev/shlomo/survivalmarket/trade/ItemChangeResult.class",
        "dev/shlomo/survivalmarket/restock/RestockService.class",
        "dev/shlomo/survivalmarket/restock/RestockState.class",
        "dev/shlomo/survivalmarket/restock/RestockReport.class",
        "data/survivalmarket/market/integration-products.json",
        "assets/survivalmarket/lang/zh_cn.json",
        "assets/survivalmarket/lang/en_us.json",
        "assets/survivalmarket/models/item/coin.json",
        "assets/survivalmarket/textures/item/coin.png",
        "data/survivalmarket/recipe/trading_board.json",
        "data/survivalmarket/loot_table/blocks/trading_board.json",
        "data/minecraft/tags/block/mineable/axe.json",
    }
    required.update(f"assets/survivalmarket/blockstates/{block}.json" for block in BLOCKS)
    required.update(f"assets/survivalmarket/textures/block/{block}.png" for block in BLOCKS)
    errors.extend(f"JAR 缺少：{name}" for name in sorted(required - names))

    if any(name.endswith("Mixin.class") for name in names):
        errors.append("JAR 不应包含 Mixin")
    if any("integrationprobe" in name.lower() for name in names):
        errors.append("正式 JAR 不应包含隔离联动测试探针")
    if "dev/shlomo/survivalmarket/stall/StallBlock.class" in names:
        errors.append("JAR 仍包含已删除的摊位方块类")
    for block in REMOVED_BLOCKS:
        removed = {
            f"assets/survivalmarket/blockstates/{block}.json",
            f"assets/survivalmarket/models/block/{block}.json",
            f"assets/survivalmarket/items/{block}.json",
            f"assets/survivalmarket/textures/block/{block}.png",
        }
        errors.extend(f"JAR 仍包含旧摊位资源：{name}" for name in sorted(removed & names))

if fabric.get("version") != VERSION:
    errors.append(f"JAR 版本未正确展开：{fabric.get('version')!r}")
if fabric.get("id") != "survivalmarket":
    errors.append(f"JAR Mod ID 不正确：{fabric.get('id')!r}")
if set(fabric.get("suggests", {})) != {"ganyssurface", "ganysnether", "farmersdelight", "twilightforest"}:
    errors.append("JAR 可选联动范围不正确")

if errors:
    print("\n".join(errors))
    sys.exit(1)

digest = hashlib.sha256(JAR.read_bytes()).hexdigest()
print(f"当前 JAR 校验通过：{JAR.name}")
print(f"文件大小：{JAR.stat().st_size} 字节")
print(f"SHA-256：{digest}")
print("版本、入口、注册、联动检测类与资源均已打包；含交易板配方、斧头标签和掉落表，无 Mixin、无旧摊位资源。")
