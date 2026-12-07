from pathlib import Path
import copy
import hashlib
import json
import shutil
import zipfile

ROOT = Path(__file__).resolve().parent
PACK = ROOT / "datapacks" / "survival-market-expansion"
CATALOG = PACK / "data" / "survivalmarket" / "market" / "products" / "expansion.json"
BASE_FILE = ROOT / "src" / "main" / "resources" / "data" / "survivalmarket" / "market" / "integration-products.json"

MINER = [
    ("charcoal", "木炭", 2), ("flint", "燧石", 2),
    ("iron_nugget", "铁粒", 2), ("gold_nugget", "金粒", 2),
    ("gold_ingot", "金锭", 4), ("diamond", "钻石", 8),
    ("emerald", "绿宝石", 6), ("quartz", "下界石英", 3),
    ("amethyst_shard", "紫水晶碎片", 3), ("prismarine_shard", "海晶碎片", 4),
    ("prismarine_crystals", "海晶砂粒", 4), ("glowstone_dust", "荧石粉", 3),
    ("coal_ore", "煤矿石", 3), ("iron_ore", "铁矿石", 3),
    ("copper_ore", "铜矿石", 3), ("gold_ore", "金矿石", 4),
    ("redstone_ore", "红石矿石", 4), ("lapis_ore", "青金石矿石", 4),
    ("diamond_ore", "钻石矿石", 10), ("emerald_ore", "绿宝石矿石", 8),
    ("deepslate_coal_ore", "深层煤矿石", 3), ("deepslate_iron_ore", "深层铁矿石", 3),
    ("deepslate_gold_ore", "深层金矿石", 4), ("deepslate_diamond_ore", "深层钻石矿石", 10),
]
QUARRY = [
    ("mossy_cobblestone", "苔石", 2), ("stone_bricks", "石砖", 2),
    ("mossy_stone_bricks", "苔石砖", 2), ("cracked_stone_bricks", "裂纹石砖", 2),
    ("smooth_stone", "平滑石头", 2), ("cobbled_deepslate", "深板岩圆石", 2),
    ("deepslate", "深板岩", 2), ("polished_deepslate", "磨制深板岩", 2),
    ("deepslate_bricks", "深板岩砖", 2), ("deepslate_tiles", "深板岩瓦", 2),
    ("tuff", "凝灰岩", 2), ("polished_tuff", "磨制凝灰岩", 2),
    ("tuff_bricks", "凝灰岩砖", 2), ("calcite", "方解石", 3),
    ("dripstone_block", "滴水石块", 3), ("basalt", "玄武岩", 2),
    ("blackstone", "黑石", 2), ("polished_blackstone", "磨制黑石", 3),
    ("polished_blackstone_bricks", "磨制黑石砖", 3), ("bricks", "红砖块", 3),
    ("mud_bricks", "泥砖", 2), ("sandstone", "砂岩", 2),
    ("red_sandstone", "红砂岩", 2), ("red_sand", "红沙", 2),
]
PASTURE_MOD = [
    ("bacon", "生培根", 2), ("chicken_cuts", "生鸡肉丁", 2),
    ("cod_slice", "生鳕鱼片", 2), ("ham", "火腿", 3),
    ("minced_beef", "牛肉馅", 2), ("mutton_chops", "生羊排", 2),
    ("salmon_slice", "生鲑鱼片", 2), ("cabbage_leaf", "卷心菜叶", 2),
    ("raw_pasta", "生意面", 2), ("wheat_dough", "面团", 2),
]
PASTURE_VANILLA = [
    ("egg", "鸡蛋", 2), ("wheat", "小麦", 2), ("carrot", "胡萝卜", 2),
    ("potato", "马铃薯", 2), ("beetroot", "甜菜根", 2),
    ("sweet_berries", "甜浆果", 2), ("cocoa_beans", "可可豆", 2), ("apple", "苹果", 2),
]
GANY = [("cooked_egg", "水煮蛋", 2), ("cup_of_tea", "一杯茶", 2)]
ARMOR = [
    ("diamond_helmet", "钻石头盔", 10, 15),
    ("diamond_chestplate", "钻石胸甲", 14, 20),
    ("diamond_leggings", "钻石护腿", 12, 18),
    ("diamond_boots", "钻石靴子", 10, 15),
]


def grouped(mod, item, name, stall, category, order, price, product_type):
    return {
        "productId": f"expansion_{mod}_{item}",
        "sourceMod": mod,
        "itemId": f"{mod}:{item}",
        "displayName": name,
        "stallType": stall,
        "productType": product_type,
        "guiCategory": category,
        "guiOrder": order,
        "requiredAdvancement": None,
        "initialStock": 32,
        "minimumStock": 8,
        "maximumStock": 64,
        "allowPlayerBuy": True,
        "allowPlayerSell": True,
        "stopBuyingStock": 56,
        "buyPriceTiers": [
            {"minimumStock": 33, "maximumStock": 64, "price": price},
            {"minimumStock": 1, "maximumStock": 32, "price": price + 1},
        ],
        "sellPriceTiers": [
            {"minimumStock": 33, "maximumStock": 55, "price": max(1, price // 2)},
            {"minimumStock": 0, "maximumStock": 32, "price": max(1, (price + 1) // 2)},
        ],
        "restock": {
            "policy": "RARE_REFRESH" if price >= 8 else "BASIC",
            "interval": 180 if price >= 8 else 60,
            "maximumInterval": 180 if price >= 8 else 60,
            "amount": 32,
        },
    }


products = []
for index, (item, name, price) in enumerate(MINER):
    products.append(grouped("minecraft", item, name, "MINER", "MINERAL", 1000 + index * 10, price, "MINERAL"))
for index, (item, name, price) in enumerate(QUARRY):
    products.append(grouped("minecraft", item, name, "QUARRY", "STONE", 1000 + index * 10, price, "BUILDING_MATERIAL"))
for index, (item, name, price) in enumerate(PASTURE_MOD):
    products.append(grouped("farmersdelight", item, name, "PASTURE", "RAW_FOOD", 1000 + index * 10, price, "RAW_INGREDIENT"))
for index, (item, name, price) in enumerate(PASTURE_VANILLA):
    products.append(grouped("minecraft", item, name, "PASTURE", "RAW_FOOD", 2000 + index * 10, price, "RAW_INGREDIENT"))
for index, (item, name, price) in enumerate(GANY):
    product = grouped("ganyssurface", item, name, "PASTURE", "GANY_KITCHEN", 1000 + index * 10, price, "COOKED_FOOD")
    product["allowPlayerSell"] = False
    product["stopBuyingStock"] = 0
    product["sellPriceTiers"] = []
    products.append(product)
for index, (item, name, high_stock_price, low_stock_price) in enumerate(ARMOR):
    products.append({
        "productId": f"expansion_minecraft_{item}", "sourceMod": "minecraft",
        "itemId": f"minecraft:{item}", "displayName": name,
        "stallType": "DIAMOND_CRAFTER", "productType": "DIAMOND_ARMOR",
        "guiCategory": "GENERAL", "guiOrder": 1000 + index * 10,
        "requiredAdvancement": None, "initialStock": 1, "minimumStock": 0, "maximumStock": 3,
        "allowPlayerBuy": True, "allowPlayerSell": False, "stopBuyingStock": 0,
        "buyPriceTiers": [
            {"minimumStock": 2, "maximumStock": 3, "price": high_stock_price},
            {"minimumStock": 1, "maximumStock": 1, "price": low_stock_price},
        ],
        "sellPriceTiers": [],
        "restock": {"policy": "RARE_REFRESH", "interval": 180, "maximumInterval": 180, "amount": 1},
    })

assert len(products) == 72, len(products)
base = json.loads(BASE_FILE.read_text(encoding="utf-8"))
assert not {p["itemId"] for p in products} & {p["itemId"] for p in base["products"]}
root = {
    "schemaVersion": 1,
    "timeUnit": "SECONDS",
    "existingWorldStartEmpty": True,
    "guiCategories": [
        {"id": "MINERAL", "title": "扩展矿物", "order": 5, "requiredMod": None},
        {"id": "STONE", "title": "扩展石材", "order": 6, "requiredMod": None},
        {"id": "RAW_FOOD", "title": "农牧原料", "order": 15, "requiredMod": None},
        {"id": "GANY_KITCHEN", "title": "Gany 茶点", "order": 25, "requiredMod": "ganyssurface"},
    ],
    "products": products,
}
if PACK.exists():
    shutil.rmtree(PACK)
CATALOG.parent.mkdir(parents=True)
(PACK / "pack.mcmeta").write_text(json.dumps({
    "pack": {
        "pack_format": 107,
        "min_format": [107, 1],
        "max_format": [107, 1],
        "description": "生存集市 0.12.2：72 种扩展商品"
    }
}, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
CATALOG.write_text(json.dumps(root, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")

zip_path = ROOT / "build" / "libs" / "survival-market-expansion-0.12.2.zip"
zip_path.parent.mkdir(parents=True, exist_ok=True)
with zipfile.ZipFile(zip_path, "w", zipfile.ZIP_DEFLATED) as archive:
    for path in sorted(PACK.rglob("*")):
        if path.is_file():
            archive.write(path, path.relative_to(PACK).as_posix())
print(f"扩展商品：{len(products)}；总计：{len(products) + len(base['products'])}")
for stall in ("MINER", "QUARRY", "PASTURE", "DIAMOND_CRAFTER"):
    print(stall, sum(p["stallType"] == stall for p in products))
print(f"数据包：{PACK}")
print(f"ZIP：{zip_path}")
print(f"SHA-256：{hashlib.sha256(zip_path.read_bytes()).hexdigest()}")
