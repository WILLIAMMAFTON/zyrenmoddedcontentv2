package net.zyren.cultivation.client;

import net.minecraft.world.entity.player.Player;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import net.neoforged.neoforge.common.util.TriState;

/** Concealed players (Dark -> Shadow) have no name tag. */
@EventBusSubscriber(modid = "zyrenmoddedcontent_v2", value = Dist.CLIENT)
public final class ConcealedNameTags {
	private ConcealedNameTags() {
	}

	@SubscribeEvent
	public static void onNameTag(RenderNameTagEvent event) {
		if (event.getEntity() instanceof Player p && ClientConcealed.isConcealed(p.getId()))
			event.setCanRender(TriState.FALSE);
	}
}
