from pathlib import Path
import json
import sys

ROOT = Path(__file__).resolve().parent
RESOURCES = ROOT / "src" / "main" / "resources"
ASSETS = RESOURCES / "assets" / "survivalmarket"
DATA = RESOURCES / "data"
BLOCK = "trading_board"
REMOVED_BLOCKS = ["diamond_crafter", "miner_stall", "quarry_stall", "logger_stall", "pasture_stall"]
errors = []

for path in RESOURCES.rglob("*.json"):
    try:
        json.loads(path.read_text(encoding="utf-8"))
    except (ValueError, UnicodeDecodeError) as exc:
        errors.append(f"JSON 无效：{path.relative_to(ROOT)}：{exc}")

required = [
    ASSETS / "blockstates" / f"{BLOCK}.json",
    ASSETS / "models" / "block" / f"{BLOCK}.json",
    ASSETS / "items" / f"{BLOCK}.json",
    ASSETS / "textures" / "block" / f"{BLOCK}.png",
    ASSETS / "models" / "item" / "coin.json",
    ASSETS / "items" / "coin.json",
    ASSETS / "textures" / "item" / "coin.png",
    ASSETS / "lang" / "zh_cn.json",
    ASSETS / "lang" / "en_us.json",
    DATA / "survivalmarket" / "recipe" / "trading_board.json",
    DATA / "survivalmarket" / "loot_table" / "blocks" / "trading_board.json",
    DATA / "minecraft" / "tags" / "block" / "mineable" / "axe.json",
]
for path in required:
    if not path.is_file():
        errors.append(f"缺少资源：{path.relative_to(ROOT)}")

for block in REMOVED_BLOCKS:
    for path in [
        ASSETS / "blockstates" / f"{block}.json",
        ASSETS / "models" / "block" / f"{block}.json",
        ASSETS / "items" / f"{block}.json",
        ASSETS / "textures" / "block" / f"{block}.png",
    ]:
        if path.exists():
            errors.append(f"已删除摊位仍有资源：{path.relative_to(ROOT)}")
if (ROOT / "src" / "main" / "java" / "dev" / "shlomo" / "survivalmarket" / "stall" / "StallBlock.java").exists():
    errors.append("已删除摊位仍有 StallBlock.java")

recipe_path = DATA / "survivalmarket" / "recipe" / "trading_board.json"
if recipe_path.is_file():
    recipe = json.loads(recipe_path.read_text(encoding="utf-8"))
    if recipe.get("type") != "minecraft:crafting_shaped" or recipe.get("pattern") != ["PPP", "SAS", "PPP"]:
        errors.append("交易板配方类型或图案不正确")
    if recipe.get("key") != {"P": "#minecraft:planks", "S": "minecraft:stick", "A": "minecraft:paper"}:
        errors.append("交易板配方必须为任意木板 6、木棍 2、纸 1")
    if recipe.get("result") != {"id": "survivalmarket:trading_board", "count": 1}:
        errors.append("交易板配方产物不正确")

axe_path = DATA / "minecraft" / "tags" / "block" / "mineable" / "axe.json"
if axe_path.is_file():
    axe = json.loads(axe_path.read_text(encoding="utf-8"))
    if "survivalmarket:trading_board" not in axe.get("values", []):
        errors.append("交易板未加入斧头挖掘标签")

loot_path = DATA / "survivalmarket" / "loot_table" / "blocks" / "trading_board.json"
if loot_path.is_file():
    loot = json.loads(loot_path.read_text(encoding="utf-8"))
    entries = [entry for pool in loot.get("pools", []) for entry in pool.get("entries", [])]
    if not any(entry.get("type") == "minecraft:item" and entry.get("name") == "survivalmarket:trading_board"
               for entry in entries):
        errors.append("交易板掉落表不会掉落交易板物品")

if list((ROOT / "src").rglob("*Mixin*.java")):
    errors.append("工程中仍有示例 Mixin")
if list(RESOURCES.glob("*mixins.json")):
    errors.append("工程中仍有 Mixin 配置")

for path in (ROOT / "src" / "main" / "java" / "dev" / "shlomo" / "survivalmarket" / "restock").glob("*.java"):
    source = path.read_text(encoding="utf-8")
    if "survivalmarket.coin" in source or "CoinService" in source or "CoinLedgerService" in source:
        errors.append(f"补货模块不得依赖金币服务：{path.name}")

fabric = json.loads((RESOURCES / "fabric.mod.json").read_text(encoding="utf-8"))
if fabric["id"] != "survivalmarket":
    errors.append("Mod ID 不正确")
if set(fabric["suggests"]) != {"ganyssurface", "ganysnether", "farmersdelight", "twilightforest"}:
    errors.append("可选联动范围不正确")
if "ganysnether" in fabric.get("depends", {}) or "ganysend" in fabric.get("depends", {}):
    errors.append("剔除模组被错误设为依赖")

if errors:
    print("\n".join(errors))
    sys.exit(1)

print("资源校验通过：1 个金币物品、1 个交易板；含合成配方、斧头标签和掉落表，五个旧摊位方块无残留。")
