package nl.coolmenu;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

public class CoolSettingsScreen extends Screen {
	private final Screen parent;
	private int index = 0;

	public CoolSettingsScreen(Screen parent) {
		super(Text.literal("CoolMenu instellingen"));
		this.parent = parent;
	}

	private static Text label(String name, boolean on) {
		return Text.literal(name + ": ")
			.append(Text.literal(on ? "AAN" : "UIT").formatted(on ? Formatting.GREEN : Formatting.RED));
	}

	private int slotX() {
		return this.width / 2 + (index % 2 == 0 ? -155 : 5);
	}

	private int slotY() {
		return 60 + (index / 2) * 24;
	}

	private void toggle(String name, BooleanSupplier get, Consumer<Boolean> set) {
		int x = slotX();
		int y = slotY();
		index++;
		this.addDrawableChild(ButtonWidget.builder(label(name, get.getAsBoolean()), b -> {
			set.accept(!get.getAsBoolean());
			b.setMessage(label(name, get.getAsBoolean()));
			CoolConfig.save();
		}).dimensions(x, y, 150, 20).build());
	}

	@Override
	protected void init() {
		index = 0;
		CoolConfig c = CoolConfig.get();

		toggle("CoolMenu", () -> c.enabled, v -> c.enabled = v);
		toggle("Knoppen + sliders", () -> c.themedButtons, v -> c.themedButtons = v);
		toggle("Knoppen in wereld", () -> c.buttonsInWorld, v -> c.buttonsInWorld = v);
		toggle("Achtergrond", () -> c.overlay, v -> c.overlay = v);
		toggle("Gloed animatie", () -> c.glowAnimation, v -> c.glowAnimation = v);
		toggle("Pauzemenu themen", () -> c.themePauseMenu, v -> c.themePauseMenu = v);
		toggle("Kisten/GUI themen", () -> c.themedGuis, v -> c.themedGuis = v);

		int ax = slotX();
		int ay = slotY();
		index++;
		this.addDrawableChild(ButtonWidget.builder(Text.literal("Accentkleur: " + CoolConfig.ACCENT_NAMES[c.accent]), b -> {
			c.accent = (c.accent + 1) % CoolConfig.ACCENTS.length;
			b.setMessage(Text.literal("Accentkleur: " + CoolConfig.ACCENT_NAMES[c.accent]));
			CoolConfig.save();
		}).dimensions(ax, ay, 150, 20).build());

		int dx = slotX();
		int dy = slotY();
		index++;
		this.addDrawableChild(ButtonWidget.builder(Text.literal("Donkerte: " + CoolConfig.DIM_NAMES[c.dim]), b -> {
			c.dim = (c.dim + 1) % CoolConfig.DIM_NAMES.length;
			b.setMessage(Text.literal("Donkerte: " + CoolConfig.DIM_NAMES[c.dim]));
			CoolConfig.save();
		}).dimensions(dx, dy, 150, 20).build());

		this.addDrawableChild(ButtonWidget.builder(Text.literal("Klaar"), b -> this.close())
			.dimensions(this.width / 2 - 100, this.height - 30, 200, 20).build());
	}

	@Override
	public void render(DrawContext context, int mouseX, int mouseY, float delta) {
		super.render(context, mouseX, mouseY, delta);
		context.drawCenteredTextWithShadow(this.textRenderer, this.title, this.width / 2, 24, 0xFFFFFFFF);
		context.drawCenteredTextWithShadow(this.textRenderer,
			Text.literal("Wijzigingen worden direct opgeslagen"), this.width / 2, 38, 0xFF8890B0);
	}

	@Override
	public void close() {
		this.client.setScreen(parent);
	}
}
