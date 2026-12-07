package dev.shlomo.survivalmarket.registry;

import dev.shlomo.survivalmarket.stall.TradingBoardBlock;
import java.util.function.Function;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.references.BlockItemId;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;

public final class ModBlocks {
	public static final Block TRADING_BOARD = register(
		ModBlockItemIds.TRADING_BOARD,
		TradingBoardBlock::new,
		BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_PLANKS)
			.strength(2.0F, 3.0F)
			.requiresCorrectToolForDrops()
	);

	private ModBlocks() {
	}

	public static void initialize() {
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FUNCTIONAL_BLOCKS)
			.register(output -> output.accept(TRADING_BOARD.asItem()));
	}

	private static Block register(
		BlockItemId id,
		Function<BlockBehaviour.Properties, Block> blockFactory,
		BlockBehaviour.Properties properties
	) {
		Block block = blockFactory.apply(properties.setId(id.block()));
		Registry.register(BuiltInRegistries.BLOCK, id.block(), block);
		BlockItem blockItem = new BlockItem(
			block,
			new Item.Properties().useBlockDescriptionPrefix().setId(id.item())
		);
		Registry.register(BuiltInRegistries.ITEM, id.item(), blockItem);
		return block;
	}
}
