package net.zyren.cultivation.client;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import net.zyren.cultivation.network.HearthActionRequest;
import net.zyren.cultivation.network.HearthStatusMessage;
import net.zyren.cultivation.system.QiGain;
import net.zyren.cultivation.system.QiHearths;

/**
 * Qi Network Hearth GUI, without touching the MCreator screen: its two buttons ("start Hearth",
 * "Fill hearth" — matched by their text) send HearthActionRequest, and the Qi / on-off state is drawn
 * on top. Also the stored-Qi tooltip on a broken hearth's item.
 */
@EventBusSubscriber(modid = "zyrenmoddedcontent_v2", value = Dist.CLIENT)
public final class HearthScreenHooks {
	private static final String SCREEN_CLASS = "QinetwrkaltarGUIScreen";

	private HearthScreenHooks() {
	}

	private static boolean isHearthScreen(Screen s) {
		return s != null && s.getClass().getSimpleName().equals(SCREEN_CLASS);
	}

	@SubscribeEvent
	public static void onClick(ScreenEvent.MouseButtonPressed.Pre event) {
		HearthStatusMessage st = ClientHearth.last();
		if (event.getButton() != 0 || st == null || !isHearthScreen(event.getScreen()))
			return;
		for (GuiEventListener c : event.getScreen().children()) {
			if (!(c instanceof AbstractButton b) || !b.active || !b.visible || !b.isMouseOver(event.getMouseX(), event.getMouseY()))
				continue;
			String text = b.getMessage().getString().trim().toLowerCase(java.util.Locale.ROOT);
			if (text.equals("fill hearth"))
				PacketDistributor.sendToServer(new HearthActionRequest(st.pos(), HearthActionRequest.FILL));
			else if (text.equals("start hearth") || text.equals("stop hearth"))
				PacketDistributor.sendToServer(new HearthActionRequest(st.pos(), HearthActionRequest.TOGGLE));
			return;
		}
	}

	@SubscribeEvent
	public static void onRender(ScreenEvent.Render.Post event) {
		HearthStatusMessage st = ClientHearth.last();
		if (st == null || !isHearthScreen(event.getScreen()) || !(event.getScreen() instanceof AbstractContainerScreen<?> s))
			return;
		var font = Minecraft.getInstance().font;
		int x = s.getGuiLeft() + 8, y = s.getGuiTop() + 6;
		event.getGuiGraphics().drawString(font, "Qi: " + QiGain.fmt(Math.floor(st.qi())) + " / " + QiGain.fmt(st.capacity()), x, y + 10, 0x55FFFF, true);
		event.getGuiGraphics().drawString(font, st.on() ? "ON" : "OFF", x, y + 20, st.on() ? 0x55FF55 : 0xFF5555, true);
		if (!st.owner().isEmpty())
			event.getGuiGraphics().drawString(font, "Owner: " + st.owner(), x, y + 30, 0xAAAAAA, true);
	}

	@SubscribeEvent
	public static void onTooltip(ItemTooltipEvent event) {
		ItemStack stack = event.getItemStack();
		if (stack.isEmpty() || !stack.is(QiHearths.block().asItem()))
			return;
		double qi = QiHearths.itemQi(stack);
		if (qi >= 0)
			event.getToolTip().add(Component.literal("Stored Qi: " + QiGain.fmt(Math.floor(qi))).withStyle(ChatFormatting.AQUA));
	}
}
