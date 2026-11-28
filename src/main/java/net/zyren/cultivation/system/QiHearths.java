package net.zyren.cultivation.system;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.scores.PlayerTeam;

import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import net.zyren.cultivation.config.HearthConfig;
import net.zyren.cultivation.data.QiData;
import net.zyren.cultivation.network.HearthActionRequest;
import net.zyren.cultivation.network.HearthStatusMessage;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Qi Network Hearth — the MCreator block "qintwrkaltar" (user recs 2026-11-28). All behaviour lives
 * here, through events, so MCreator regenerating the block / GUI files can't wipe it.
 *
 *  - Holds up to 50,000 Qi (hearth-server.toml). State is in the block entity's persistent data
 *    ("NeoForgeData" -> zyren_hearth: qi, on, owner, ownerName).
 *  - Owner = the player who placed it; authorized = the owner and players on the owner's team. Only
 *    authorized players can open it. Anyone can break it.
 *  - "Fill hearth" moves all your usable Qi into it; "start Hearth" turns it on / off.
 *  - While on: once a second each authorized player within the radius is topped up (up to
 *    refill_per_second); in range of several, the fullest one is used.
 *  - Usable Qi an authorized player gains while their pool is full goes into a hearth in range (QiGain).
 *  - Broken: drops itself with its Qi / owner / state on the item (tooltip shows the Qi); placing it
 *    restores everything. Upgrade items in its slots drop as items. Explosions can't destroy it.
 * Placed hearths are remembered per dimension (saved data) so the ticker can find them.
 */
@EventBusSubscriber(modid = "zyrenmoddedcontent_v2")
public final class QiHearths {
	private QiHearths() {
	}

	public static final ResourceLocation BLOCK_ID = ResourceLocation.fromNamespaceAndPath("zyrenmoddedcontent_v2", "qintwrkaltar");
	private static final String KEY = "zyren_hearth";
	/** Class name of the MCreator menu for the hearth GUI (matched by name: generated code can change). */
	private static final String MENU_CLASS = "QinetwrkaltarGUIMenu";

	public static Block block() {
		return BuiltInRegistries.BLOCK.get(BLOCK_ID);
	}

	public static boolean isHearth(BlockState s) {
		return s.is(block());
	}

	// ================================================================== state (block entity persistent data)

	private static CompoundTag data(BlockEntity be) {
		CompoundTag root = be.getPersistentData();
		if (!root.contains(KEY, Tag.TAG_COMPOUND))
			root.put(KEY, new CompoundTag());
		return root.getCompound(KEY);
	}

	public static double qi(BlockEntity be) {
		return data(be).getDouble("qi");
	}

	private static void setQi(BlockEntity be, double qi) {
		data(be).putDouble("qi", Math.max(0, Math.min(HearthConfig.CAPACITY.get(), qi)));
		be.setChanged();
	}

	public static boolean on(BlockEntity be) {
		return data(be).getBoolean("on");
	}

	private static UUID owner(BlockEntity be) {
		CompoundTag d = data(be);
		return d.hasUUID("owner") ? d.getUUID("owner") : null;
	}

	private static String ownerName(BlockEntity be) {
		return data(be).getString("ownerName");
	}

	private static void claim(BlockEntity be, ServerPlayer p) {
		CompoundTag d = data(be);
		d.putUUID("owner", p.getUUID());
		d.putString("ownerName", p.getGameProfile().getName());
		be.setChanged();
	}

	/** The owner, or a player on the owner's team (works while the owner is offline). */
	public static boolean authorized(BlockEntity be, Player p) {
		UUID o = owner(be);
		if (o == null || o.equals(p.getUUID()))
			return true;
		String name = ownerName(be);
		if (name.isEmpty())
			return false;
		PlayerTeam team = p.level().getScoreboard().getPlayersTeam(name);
		return team != null && team == p.getTeam();
	}

	// ================================================================== the list of placed hearths

	static final class Registry extends SavedData {
		final Set<BlockPos> positions = new HashSet<>();

		static Registry load(CompoundTag tag, HolderLookup.Provider lookup) {
			Registry r = new Registry();
			ListTag list = tag.getList("hearths", Tag.TAG_COMPOUND);
			for (int i = 0; i < list.size(); i++)
				NbtUtils.readBlockPos(list.getCompound(i), "pos").ifPresent(r.positions::add);
			return r;
		}

		@Override
		public CompoundTag save(CompoundTag tag, HolderLookup.Provider lookup) {
			ListTag list = new ListTag();
			for (BlockPos p : positions) {
				CompoundTag t = new CompoundTag();
				t.put("pos", NbtUtils.writeBlockPos(p));
				list.add(t);
			}
			tag.put("hearths", list);
			return tag;
		}
	}

	private static Registry registry(ServerLevel level) {
		return level.getDataStorage().computeIfAbsent(new SavedData.Factory<>(Registry::new, Registry::load, null), "zyrenmoddedcontent_v2_hearths");
	}

	private static void add(ServerLevel level, BlockPos pos) {
		Registry r = registry(level);
		if (r.positions.add(pos.immutable()))
			r.setDirty();
	}

	private static void remove(ServerLevel level, BlockPos pos) {
		Registry r = registry(level);
		if (r.positions.remove(pos))
			r.setDirty();
	}

	/** Loaded hearths in this level (stale entries are dropped). */
	private static List<BlockEntity> loaded(ServerLevel level) {
		List<BlockEntity> out = new ArrayList<>();
		Registry r = registry(level);
		if (r.positions.isEmpty())
			return out;
		boolean changed = false;
		for (var it = r.positions.iterator(); it.hasNext();) {
			BlockPos pos = it.next();
			if (!level.isLoaded(pos))
				continue;
			BlockEntity be = level.getBlockEntity(pos);
			if (be == null || !isHearth(level.getBlockState(pos))) {
				it.remove();
				changed = true;
				continue;
			}
			out.add(be);
		}
		if (changed)
			r.setDirty();
		return out;
	}

	private static boolean inRange(BlockEntity be, Player p) {
		return p.level() == be.getLevel() && be.getBlockPos().getCenter().distanceToSqr(p.position()) <= sq(HearthConfig.RADIUS.get());
	}

	private static double sq(double d) {
		return d * d;
	}

	// ================================================================== refilling + overflow

	@SubscribeEvent
	public static void onServerTick(ServerTickEvent.Post event) {
		MinecraftServer server = event.getServer();
		if (server.getTickCount() % 20 != 0)
			return;
		double rate = HearthConfig.REFILL_PER_SECOND.get();
		for (ServerLevel level : server.getAllLevels()) {
			List<BlockEntity> hearths = loaded(level);
			if (hearths.isEmpty())
				continue;
			for (ServerPlayer p : level.players()) {
				if (!p.isAlive() || p.isSpectator())
					continue;
				QiData q = QiData.of(p);
				double need = q.getCoreMax() - q.getCoreAmount();
				if (q.getCoreLevel() < 1 || need <= 0.0001)
					continue;
				BlockEntity best = null;
				for (BlockEntity be : hearths)
					if (on(be) && qi(be) > 0 && inRange(be, p) && authorized(be, p) && (best == null || qi(be) > qi(best)))
						best = be;
				if (best == null)
					continue;
				double give = Math.min(Math.min(need, rate), qi(best));
				double added = QiCoreStorage.addQi(p, give);
				if (added > 0)
					setQi(best, qi(best) - added);
			}
		}
		sendOpenStatus(server);
	}

	/** Usable Qi that didn't fit in the player's pool: a hearth in range takes what it can. @return amount stored */
	public static double absorbOverflow(ServerPlayer p, double amount) {
		if (amount <= 0 || !HearthConfig.OVERFLOW_FEEDS_HEARTH.get())
			return 0;
		double left = amount;
		double cap = HearthConfig.CAPACITY.get();
		for (BlockEntity be : loaded(p.serverLevel())) {
			if (left <= 0)
				break;
			if (!inRange(be, p) || !authorized(be, p))
				continue;
			double take = Math.min(left, cap - qi(be));
			if (take > 0) {
				setQi(be, qi(be) + take);
				left -= take;
			}
		}
		return amount - left;
	}

	// ================================================================== GUI

	/** Player -> hearth they opened (status is sent while that menu stays open). */
	private static final Map<UUID, BlockPos> OPEN = new HashMap<>();

	private static void sendStatus(ServerPlayer p, BlockEntity be) {
		String name = ownerName(be);
		PacketDistributor.sendToPlayer(p, new HearthStatusMessage(be.getBlockPos(), qi(be), HearthConfig.CAPACITY.get(), on(be), name));
	}

	private static void sendOpenStatus(MinecraftServer server) {
		if (OPEN.isEmpty())
			return;
		for (var it = OPEN.entrySet().iterator(); it.hasNext();) {
			var e = it.next();
			ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
			if (p == null || !p.containerMenu.getClass().getSimpleName().equals(MENU_CLASS)) {
				it.remove();
				continue;
			}
			BlockEntity be = p.level().getBlockEntity(e.getValue());
			if (be == null || !isHearth(p.level().getBlockState(e.getValue()))) {
				it.remove();
				continue;
			}
			sendStatus(p, be);
		}
	}

	/** Only authorized players can open it; an unowned hearth is claimed by the first opener. */
	@SubscribeEvent
	public static void onRightClick(PlayerInteractEvent.RightClickBlock event) {
		if (!(event.getEntity() instanceof ServerPlayer p) || !isHearth(event.getLevel().getBlockState(event.getPos())))
			return;
		if (p.isShiftKeyDown() && !p.getMainHandItem().isEmpty())
			return; // placing a block against it
		BlockEntity be = event.getLevel().getBlockEntity(event.getPos());
		if (be == null)
			return;
		if (owner(be) == null)
			claim(be, p);
		add(p.serverLevel(), event.getPos());
		if (!authorized(be, p)) {
			event.setCanceled(true);
			p.displayClientMessage(Component.literal("This Qi Network Hearth belongs to " + ownerName(be) + ".").withStyle(ChatFormatting.RED), true);
			return;
		}
		OPEN.put(p.getUUID(), event.getPos().immutable());
		sendStatus(p, be);
	}

	/** A GUI button (HearthActionRequest). */
	public static void action(ServerPlayer p, BlockPos pos, int action) {
		if (!pos.equals(OPEN.get(p.getUUID())) || pos.getCenter().distanceToSqr(p.position()) > sq(HearthConfig.USE_RANGE.get())
				|| !isHearth(p.level().getBlockState(pos)))
			return;
		BlockEntity be = p.level().getBlockEntity(pos);
		if (be == null || !authorized(be, p))
			return;
		if (action == HearthActionRequest.FILL) {
			double move = Math.min(HearthConfig.CAPACITY.get() - qi(be), QiData.of(p).getCoreAmount());
			if (move > 0 && QiCoreStorage.trySpendQi(p, move)) {
				setQi(be, qi(be) + move);
				p.displayClientMessage(Component.literal("Moved " + QiGain.fmt(move) + " Qi into the hearth."), true);
			} else
				p.displayClientMessage(Component.literal(move <= 0 && QiData.of(p).getCoreAmount() > 0 ? "The hearth is full." : "You have no Qi to give."), true);
		} else if (action == HearthActionRequest.TOGGLE) {
			data(be).putBoolean("on", !on(be));
			be.setChanged();
			p.displayClientMessage(Component.literal("Hearth " + (on(be) ? "started." : "stopped.")), true);
		}
		sendStatus(p, be);
	}

	// ================================================================== placing / breaking

	@SubscribeEvent
	public static void onPlace(BlockEvent.EntityPlaceEvent event) {
		if (!(event.getLevel() instanceof ServerLevel level) || !isHearth(event.getPlacedBlock()))
			return;
		add(level, event.getPos());
		BlockEntity be = level.getBlockEntity(event.getPos());
		if (be != null && owner(be) == null && event.getEntity() instanceof ServerPlayer p)
			claim(be, p); // a hearth placed back keeps its saved owner
	}

	@SubscribeEvent
	public static void onBreak(BlockEvent.BreakEvent event) {
		if (event.getLevel() instanceof ServerLevel level && isHearth(event.getState()))
			remove(level, event.getPos());
	}

	/** The dropped hearth item carries its Qi, owner and on/off state (not its slots: those drop as items). */
	@SubscribeEvent
	public static void onDrops(BlockDropsEvent event) {
		BlockEntity be = event.getBlockEntity();
		if (be == null || !isHearth(event.getState()))
			return;
		BlockEntityType<?> type = be.getType();
		ResourceLocation typeId = BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(type);
		if (typeId == null)
			return;
		CompoundTag tag = new CompoundTag();
		tag.putString("id", typeId.toString());
		CompoundTag forge = new CompoundTag();
		forge.put(KEY, data(be).copy());
		tag.put("NeoForgeData", forge);
		for (ItemEntity drop : event.getDrops()) {
			ItemStack stack = drop.getItem();
			if (stack.is(block().asItem())) {
				stack.set(DataComponents.BLOCK_ENTITY_DATA, CustomData.of(tag));
				break;
			}
		}
	}

	@SubscribeEvent
	public static void onExplosion(ExplosionEvent.Detonate event) {
		if (HearthConfig.BLAST_PROOF.get())
			event.getAffectedBlocks().removeIf(pos -> isHearth(event.getLevel().getBlockState(pos)));
	}

	@SubscribeEvent
	public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
		OPEN.remove(event.getEntity().getUUID());
	}

	public static void resetAll() {
		OPEN.clear();
	}

	/** Stored Qi on a hearth item (tooltip), or -1. */
	public static double itemQi(ItemStack stack) {
		CustomData d = stack.get(DataComponents.BLOCK_ENTITY_DATA);
		if (d == null)
			return -1;
		CompoundTag t = d.copyTag().getCompound("NeoForgeData").getCompound(KEY);
		return t.contains("qi") ? t.getDouble("qi") : -1;
	}
}
