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
VERSION = "0.15.0"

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

TWILIGHT_LOGS = []
for prefix, label, sapling in [
    ("twilight_oak", "暮色橡木", "twilight_oak_sapling"),
    ("canopy", "苍穹木", "canopy_sapling"),
    ("dark", "黑木", "darkwood_sapling"),
    ("mangrove", "暮色红树", "mangrove_sapling"),
    ("time", "时光木", "time_sapling"),
    ("transformation", "变化木", "transformation_sapling"),
    ("mining", "矿石木", "mining_sapling"),
    ("sorting", "分类木", "sorting_sapling"),
]:
    TWILIGHT_LOGS.extend([
        (f"{prefix}_planks", f"{label}木板"),
        (sapling, f"{label}树苗"),
        (f"{prefix}_slab", f"{label}台阶"),
        (f"{prefix}_stairs", f"{label}楼梯"),
    ])
for prefix, label in [
    ("time", "时光"), ("transformation", "变化"), ("mining", "矿石"), ("sorting", "分类"),
]:
    TWILIGHT_LOGS.append((f"{prefix}_log", f"{label}原木"))

TWILIGHT_MINERAL = [
    ("liveroot_block", "活根块", 8),
    ("cracked_deadrock", "裂纹死岩", 3),
    ("trollsteinn", "巨魔岩石", 4),
    ("trollvidr", "巨魔藤蔓", 2),
]
TWILIGHT_BUILDING = [
    ("underbrick", "地下砖", 3), ("underbrick_floor", "磨制地下砖", 4),
    ("cracked_underbrick", "裂纹地下砖", 3), ("mossy_underbrick", "生苔地下砖", 3),
    ("mazestone", "迷宫石", 4), ("mazestone_brick", "迷宫石砖", 4),
    ("cracked_mazestone", "裂纹迷宫石砖", 4), ("mossy_mazestone", "生苔迷宫石砖", 4),
    ("cut_mazestone", "雕纹迷宫石", 4), ("decorative_mazestone", "装饰迷宫石砖", 5),
    ("mazestone_border", "迷宫石沿", 5), ("mazestone_mosaic", "迷宫镶石", 5),
    ("aurora_block", "极光方块", 7), ("aurora_pillar", "极光柱", 7),
    ("aurora_slab", "极光台阶", 7), ("auroralized_glass", "极光化玻璃", 8),
    ("towerwood", "塔木木板", 4), ("cracked_towerwood", "破裂塔木木板", 4),
    ("mossy_towerwood", "生苔塔木木板", 4), ("encased_towerwood", "封装塔木木板", 5),
    ("giant_cobblestone", "巨型圆石", 6), ("giant_leaves", "巨型树叶", 5),
    ("giant_log", "巨型原木", 6), ("giant_obsidian", "巨型黑曜石", 10),
]
TWILIGHT_FARM = [
    ("maze_slime_ball", "迷宫黏液球", 4, "RAW_INGREDIENT"),
    ("gelatinous_maze_slime_drop", "黏胶迷宫史莱姆液滴", 5, "RAW_INGREDIENT"),
    ("trollber", "巨魔莓", 3, "RAW_INGREDIENT"),
    ("huge_lily_pad", "巨型睡莲", 3, "RAW_INGREDIENT"),
    ("huge_water_lily", "巨型荷花", 3, "RAW_INGREDIENT"),
    ("maze_wafer", "迷宫薄饼", 4, "COOKED_FOOD"),
]

REDSTONE = [
    ("redstone_torch", "红石火把", 3), ("redstone_block", "红石块", 4),
    ("repeater", "红石中继器", 5), ("comparator", "红石比较器", 6),
    ("observer", "侦测器", 6), ("target", "标靶", 4),
    ("daylight_detector", "阳光探测器", 5), ("note_block", "音符盒", 3),
    ("sculk_sensor", "幽匿感测体", 10), ("calibrated_sculk_sensor", "校频幽匿感测体", 12),
    ("lightning_rod", "避雷针", 4), ("lever", "拉杆", 2),
    ("stone_button", "石头按钮", 2), ("oak_button", "橡木按钮", 2),
    ("stone_pressure_plate", "石头压力板", 2), ("oak_pressure_plate", "橡木压力板", 2),
    ("heavy_weighted_pressure_plate", "重质测重压力板", 4),
    ("light_weighted_pressure_plate", "轻质测重压力板", 4),
    ("tripwire_hook", "绊线钩", 3), ("piston", "活塞", 5),
    ("sticky_piston", "黏性活塞", 6), ("dispenser", "发射器", 5),
    ("dropper", "投掷器", 4), ("hopper", "漏斗", 8),
    ("crafter", "合成器", 8), ("tnt", "TNT", 6),
    ("slime_block", "黏液块", 4), ("honey_block", "蜂蜜块", 4),
    ("redstone_lamp", "红石灯", 5),
]
MECHANISMS = [
    ("rail", "铁轨", 3), ("powered_rail", "动力铁轨", 6),
    ("detector_rail", "探测铁轨", 5), ("activator_rail", "激活铁轨", 5),
    ("minecart", "矿车", 5), ("chest_minecart", "运输矿车", 6),
    ("furnace_minecart", "动力矿车", 6), ("tnt_minecart", "TNT 矿车", 8),
    ("hopper_minecart", "漏斗矿车", 8), ("iron_door", "铁门", 5),
    ("iron_trapdoor", "铁活板门", 5), ("oak_door", "橡木门", 2),
    ("oak_trapdoor", "橡木活板门", 2), ("chest", "箱子", 2),
    ("trapped_chest", "陷阱箱", 3), ("barrel", "木桶", 2),
    ("furnace", "熔炉", 2), ("smoker", "烟熏炉", 3),
    ("blast_furnace", "高炉", 4), ("jukebox", "唱片机", 8),
    ("bell", "钟", 6),
]

COLORS = [
    ("white", "白色"), ("light_gray", "淡灰色"), ("gray", "灰色"), ("black", "黑色"),
    ("brown", "棕色"), ("red", "红色"), ("orange", "橙色"), ("yellow", "黄色"),
    ("lime", "黄绿色"), ("green", "绿色"), ("cyan", "青色"), ("light_blue", "淡蓝色"),
    ("blue", "蓝色"), ("purple", "紫色"), ("magenta", "品红色"), ("pink", "粉红色"),
]


def colored(suffix, name, price):
    return [(f"{color}_{suffix}", f"{label}{name}", price) for color, label in COLORS]


DYED_FIBER = colored("wool", "羊毛", 3) + colored("carpet", "地毯", 2)
DYED_CLAY = colored("terracotta", "陶瓦", 3) + colored("glazed_terracotta", "带釉陶瓦", 5)
DYED_CONCRETE = colored("concrete", "混凝土", 3) + colored("concrete_powder", "混凝土粉末", 3)
DYED_GLASS = [
    ("glass", "玻璃", 3), ("glass_pane", "玻璃板", 3), ("tinted_glass", "遮光玻璃", 5),
] + colored("stained_glass", "染色玻璃", 4) + colored("stained_glass_pane", "染色玻璃板", 4)

DECOR_STONE = [
    ("stone_slab", "石头台阶", 2), ("stone_stairs", "石头楼梯", 2),
    ("smooth_stone_slab", "平滑石头台阶", 2),
]
for prefix, name, price in [
    ("cobblestone", "圆石", 2), ("mossy_cobblestone", "苔石", 3),
    ("stone_brick", "石砖", 2), ("mossy_stone_brick", "苔石砖", 3),
    ("granite", "花岗岩", 2), ("diorite", "闪长岩", 2), ("andesite", "安山岩", 2),
    ("brick", "红砖块", 3), ("mud_brick", "泥砖", 2),
]:
    DECOR_STONE.extend([
        (f"{prefix}_slab", f"{name}台阶", price),
        (f"{prefix}_stairs", f"{name}楼梯", price),
        (f"{prefix}_wall", f"{name}墙", price),
    ])
for prefix, name, price in [
    ("granite", "花岗岩", 3), ("diorite", "闪长岩", 3), ("andesite", "安山岩", 3),
]:
    DECOR_STONE.extend([
        (f"polished_{prefix}", f"磨制{name}", price),
        (f"polished_{prefix}_slab", f"磨制{name}台阶", price),
        (f"polished_{prefix}_stairs", f"磨制{name}楼梯", price),
    ])
for prefix, name, price in [("sandstone", "砂岩", 2), ("red_sandstone", "红砂岩", 3)]:
    DECOR_STONE.extend([
        (f"{prefix}_slab", f"{name}台阶", price),
        (f"{prefix}_stairs", f"{name}楼梯", price),
        (f"{prefix}_wall", f"{name}墙", price),
        (f"cut_{prefix}", f"切制{name}", price),
        (f"cut_{prefix}_slab", f"切制{name}台阶", price),
        (f"chiseled_{prefix}", f"雕纹{name}", price),
        (f"smooth_{prefix}", f"平滑{name}", price),
        (f"smooth_{prefix}_slab", f"平滑{name}台阶", price),
        (f"smooth_{prefix}_stairs", f"平滑{name}楼梯", price),
    ])
for prefix, name, price in [
    ("cobbled_deepslate", "深板岩圆石", 2), ("polished_deepslate", "磨制深板岩", 3),
    ("deepslate_brick", "深板岩砖", 3), ("deepslate_tile", "深板岩瓦", 3),
    ("tuff", "凝灰岩", 2), ("polished_tuff", "磨制凝灰岩", 3),
    ("tuff_brick", "凝灰岩砖", 3),
]:
    DECOR_STONE.extend([
        (f"{prefix}_slab", f"{name}台阶", price),
        (f"{prefix}_stairs", f"{name}楼梯", price),
        (f"{prefix}_wall", f"{name}墙", price),
    ])
DECOR_STONE.extend([
    ("chiseled_deepslate", "雕纹深板岩", 3),
    ("cracked_deepslate_bricks", "裂纹深板岩砖", 3),
    ("cracked_deepslate_tiles", "裂纹深板岩瓦", 3),
    ("chiseled_tuff", "雕纹凝灰岩", 3),
    ("chiseled_tuff_bricks", "雕纹凝灰岩砖", 3),
])

DECOR_SPECIAL = []
for prefix, name, price in [
    ("blackstone", "黑石", 2), ("polished_blackstone", "磨制黑石", 3),
    ("polished_blackstone_brick", "磨制黑石砖", 3),
]:
    DECOR_SPECIAL.extend([
        (f"{prefix}_slab", f"{name}台阶", price),
        (f"{prefix}_stairs", f"{name}楼梯", price),
        (f"{prefix}_wall", f"{name}墙", price),
    ])
DECOR_SPECIAL.extend([
    ("cracked_polished_blackstone_bricks", "裂纹磨制黑石砖", 3),
    ("chiseled_polished_blackstone", "雕纹磨制黑石", 3),
    ("polished_basalt", "磨制玄武岩", 3), ("smooth_basalt", "平滑玄武岩", 3),
    ("nether_bricks", "下界砖块", 3), ("nether_brick_slab", "下界砖台阶", 3),
    ("nether_brick_stairs", "下界砖楼梯", 3), ("nether_brick_fence", "下界砖栅栏", 3),
    ("nether_brick_wall", "下界砖墙", 3), ("cracked_nether_bricks", "裂纹下界砖块", 3),
    ("chiseled_nether_bricks", "雕纹下界砖块", 3),
    ("red_nether_bricks", "红色下界砖块", 4), ("red_nether_brick_slab", "红色下界砖台阶", 4),
    ("red_nether_brick_stairs", "红色下界砖楼梯", 4), ("red_nether_brick_wall", "红色下界砖墙", 4),
    ("quartz_block", "石英块", 4), ("quartz_bricks", "石英砖", 4),
    ("quartz_pillar", "石英柱", 4), ("chiseled_quartz_block", "雕纹石英块", 4),
    ("quartz_slab", "石英台阶", 4), ("quartz_stairs", "石英楼梯", 4),
    ("smooth_quartz", "平滑石英块", 4), ("smooth_quartz_slab", "平滑石英台阶", 4),
    ("smooth_quartz_stairs", "平滑石英楼梯", 4),
    ("prismarine", "海晶石", 5), ("prismarine_slab", "海晶石台阶", 5),
    ("prismarine_stairs", "海晶石楼梯", 5), ("prismarine_bricks", "海晶石砖", 5),
    ("prismarine_brick_slab", "海晶石砖台阶", 5), ("prismarine_brick_stairs", "海晶石砖楼梯", 5),
    ("dark_prismarine", "暗海晶石", 6), ("dark_prismarine_slab", "暗海晶石台阶", 6),
    ("dark_prismarine_stairs", "暗海晶石楼梯", 6), ("sea_lantern", "海晶灯", 7),
    ("purpur_block", "紫珀块", 5), ("purpur_pillar", "紫珀柱", 5),
    ("purpur_slab", "紫珀台阶", 5), ("purpur_stairs", "紫珀楼梯", 5),
    ("end_stone", "末地石", 4), ("end_stone_bricks", "末地石砖", 4),
    ("end_stone_brick_slab", "末地石砖台阶", 4), ("end_stone_brick_stairs", "末地石砖楼梯", 4),
    ("end_stone_brick_wall", "末地石砖墙", 4),
    ("packed_ice", "浮冰", 3), ("blue_ice", "蓝冰", 6), ("snow_block", "雪块", 2),
    ("glowstone", "荧石", 4), ("shroomlight", "菌光体", 4),
    ("ochre_froglight", "赭黄蛙明灯", 10), ("verdant_froglight", "青翠蛙明灯", 10),
    ("pearlescent_froglight", "珠光蛙明灯", 10), ("lantern", "灯笼", 3),
    ("soul_lantern", "灵魂灯笼", 4), ("end_rod", "末地烛", 5),
    ("bookshelf", "书架", 4), ("chiseled_bookshelf", "雕纹书架", 4),
    ("iron_bars", "铁栏杆", 3), ("iron_chain", "锁链", 3), ("honeycomb_block", "蜜脾块", 3),
])
for prefix, name, price in [
    ("copper_block", "铜块", 4), ("exposed_copper", "斑驳的铜块", 4),
    ("weathered_copper", "锈蚀的铜块", 5), ("oxidized_copper", "氧化的铜块", 5),
    ("cut_copper", "切制铜块", 4), ("exposed_cut_copper", "斑驳的切制铜块", 4),
    ("weathered_cut_copper", "锈蚀的切制铜块", 5), ("oxidized_cut_copper", "氧化的切制铜块", 5),
    ("waxed_copper_block", "涂蜡铜块", 5), ("waxed_exposed_copper", "涂蜡斑驳铜块", 5),
    ("waxed_weathered_copper", "涂蜡锈蚀铜块", 6), ("waxed_oxidized_copper", "涂蜡氧化铜块", 6),
    ("waxed_cut_copper", "涂蜡切制铜块", 5), ("waxed_exposed_cut_copper", "涂蜡斑驳切制铜块", 5),
    ("waxed_weathered_cut_copper", "涂蜡锈蚀切制铜块", 6),
    ("waxed_oxidized_cut_copper", "涂蜡氧化切制铜块", 6),
]:
    DECOR_SPECIAL.append((prefix, name, price))
for prefix, name, price in [
    ("cut_copper", "切制铜", 4), ("exposed_cut_copper", "斑驳的切制铜", 4),
    ("weathered_cut_copper", "锈蚀的切制铜", 5), ("oxidized_cut_copper", "氧化的切制铜", 5),
]:
    DECOR_SPECIAL.extend([
        (f"{prefix}_slab", f"{name}台阶", price),
        (f"{prefix}_stairs", f"{name}楼梯", price),
    ])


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


def logger_product(item, name, order):
    return {
        "productId": f"expansion_twilightforest_{item}",
        "sourceMod": "twilightforest",
        "itemId": f"twilightforest:{item}",
        "displayName": name,
        "stallType": "LOGGER",
        "productType": "LOG",
        "guiCategory": "TWILIGHT_LOGS",
        "guiOrder": order,
        "requiredAdvancement": None,
        "initialStock": 64,
        "minimumStock": 64,
        "maximumStock": 640,
        "allowPlayerBuy": True,
        "allowPlayerSell": True,
        "stopBuyingStock": 576,
        "buyPriceTiers": [
            {"minimumStock": 321, "maximumStock": 640, "price": 2},
            {"minimumStock": 64, "maximumStock": 320, "price": 2},
        ],
        "sellPriceTiers": [
            {"minimumStock": 321, "maximumStock": 512, "price": 1},
            {"minimumStock": 0, "maximumStock": 320, "price": 1},
        ],
        "restock": {"policy": "BASIC", "interval": 6, "maximumInterval": 12, "amount": 64},
    }


products = []
for index, (item, name, price) in enumerate(MINER):
    products.append(grouped("minecraft", item, name, "MINER", "MINERAL", 1000 + index * 10, price, "MINERAL"))
for index, (item, name, price) in enumerate(QUARRY):
    products.append(grouped("minecraft", item, name, "QUARRY", "STONE", 1000 + index * 10, price, "BUILDING_MATERIAL"))
for category, entries, start, product_type in [
    ("REDSTONE", REDSTONE, 2000, "REDSTONE_COMPONENT"),
    ("MECHANISMS", MECHANISMS, 3000, "REDSTONE_COMPONENT"),
]:
    for index, (item, name, price) in enumerate(entries):
        products.append(grouped("minecraft", item, name, "MINER", category, start + index * 10, price, product_type))
for category, entries, start in [
    ("DYED_FIBER", DYED_FIBER, 2000),
    ("DYED_CLAY", DYED_CLAY, 3000),
    ("DYED_CONCRETE", DYED_CONCRETE, 4000),
    ("DYED_GLASS", DYED_GLASS, 5000),
    ("DECOR_STONE", DECOR_STONE, 6000),
    ("DECOR_SPECIAL", DECOR_SPECIAL, 10000),
]:
    for index, (item, name, price) in enumerate(entries):
        products.append(grouped(
            "minecraft", item, name, "QUARRY", category, start + index * 10, price, "BUILDING_MATERIAL"
        ))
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
for index, (item, name) in enumerate(TWILIGHT_LOGS):
    products.append(logger_product(item, name, 1000 + index * 10))
for index, (item, name, price) in enumerate(TWILIGHT_MINERAL):
    products.append(grouped(
        "twilightforest", item, name, "MINER", "TWILIGHT_MINERAL", 4000 + index * 10, price, "CAVE_MATERIAL"
    ))
for index, (item, name, price) in enumerate(TWILIGHT_BUILDING):
    products.append(grouped(
        "twilightforest", item, name, "QUARRY", "TWILIGHT_BUILDING", 20000 + index * 10, price, "BUILDING_MATERIAL"
    ))
for index, (item, name, price, product_type) in enumerate(TWILIGHT_FARM):
    product = grouped(
        "twilightforest", item, name, "PASTURE", "TWILIGHT_FARM", 3000 + index * 10, price, product_type
    )
    if product_type == "COOKED_FOOD":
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

assert len(products) == 498, len(products)
assert len({p["productId"] for p in products}) == len(products)
assert len({p["itemId"] for p in products}) == len(products)
base = json.loads(BASE_FILE.read_text(encoding="utf-8"))
assert not {p["itemId"] for p in products} & {p["itemId"] for p in base["products"]}
root = {
    "schemaVersion": 1,
    "timeUnit": "SECONDS",
    "existingWorldStartEmpty": True,
    "guiCategories": [
        {"id": "MINERAL", "title": "扩展矿物", "order": 5, "requiredMod": None},
        {"id": "REDSTONE", "title": "红石元件", "order": 6, "requiredMod": None},
        {"id": "MECHANISMS", "title": "机械运输", "order": 7, "requiredMod": None},
        {"id": "STONE", "title": "扩展石材", "order": 6, "requiredMod": None},
        {"id": "DYED_FIBER", "title": "羊毛地毯", "order": 7, "requiredMod": None},
        {"id": "DYED_CLAY", "title": "染色陶瓦", "order": 8, "requiredMod": None},
        {"id": "DYED_CONCRETE", "title": "混凝土", "order": 9, "requiredMod": None},
        {"id": "DYED_GLASS", "title": "染色玻璃", "order": 10, "requiredMod": None},
        {"id": "DECOR_STONE", "title": "石材衍生", "order": 11, "requiredMod": None},
        {"id": "DECOR_SPECIAL", "title": "特色建材", "order": 12, "requiredMod": None},
        {"id": "RAW_FOOD", "title": "农牧原料", "order": 15, "requiredMod": None},
        {"id": "GANY_KITCHEN", "title": "Gany 茶点", "order": 25, "requiredMod": "ganyssurface"},
        {"id": "TWILIGHT_MINERAL", "title": "暮色矿物", "order": 30, "requiredMod": "twilightforest"},
        {"id": "TWILIGHT_BUILDING", "title": "暮色建材", "order": 30, "requiredMod": "twilightforest"},
        {"id": "TWILIGHT_LOGS", "title": "暮色木料", "order": 30, "requiredMod": "twilightforest"},
        {"id": "TWILIGHT_FARM", "title": "暮色农牧", "order": 30, "requiredMod": "twilightforest"},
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
        "description": f"生存集市 {VERSION}：{len(products)} 种扩展商品"
    }
}, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
CATALOG.write_text(json.dumps(root, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")

zip_path = ROOT / "build" / "libs" / f"survival-market-expansion-{VERSION}.zip"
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
