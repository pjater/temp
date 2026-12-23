package nl.coolmenu;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;
import net.minecraft.util.Util;

import java.net.URI;
import java.util.List;

/** Pick, add and remove accounts. */
public class CoolAccountScreen extends Screen {
	private static final int ROWS = 5;

	private final Screen parent;
	private String status = "";
	private String code;
	private String website;
	private boolean busy;
	private int page;
	/** Raised on cancel/close, so an old sign-in thread stops and can no longer change this screen. */
	private int attempt;

	public CoolAccountScreen(Screen parent) {
		super(Text.literal("Accounts"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		int x = this.width / 2 - 100;
		int y = 46;
		if (code != null) {
			button("Open website", x, y + 50, 200, () -> {
				this.client.keyboard.setClipboard(code);
				Util.getOperatingSystem().open(URI.create(website));
			});
			button("Copy code", x, y + 74, 200, () -> this.client.keyboard.setClipboard(code));
			button("Cancel", x, y + 98, 200, this::cancel);
			return;
		}
		button("Done", x, this.height - 28, 200, this::close);
		if (busy) {
			return;
		}
		button(CoolAccounts.launchName() + " (launcher)", x, y, 200, () -> {
			CoolAccounts.useLaunchAccount();
			status = "Now playing as " + CoolAccounts.launchName();
			clearAndInit();
		});
		y += 24;

		if (CoolAccounts.data().clientId.isBlank()) {
			TextFieldWidget field = new TextFieldWidget(this.textRenderer, x, y + 26, 200, 20, Text.literal("Client ID"));
			field.setMaxLength(64);
			this.addDrawableChild(field);
			button("Save client ID", x, y + 50, 200, () -> {
				CoolAccounts.data().clientId = field.getText().trim();
				CoolAccounts.save();
				clearAndInit();
			});
			return;
		}

		List<CoolAccounts.Account> list = CoolAccounts.data().accounts;
		int pages = Math.max(1, (list.size() + ROWS - 1) / ROWS);
		page = Math.min(page, pages - 1);
		for (int i = page * ROWS; i < Math.min(list.size(), (page + 1) * ROWS); i++) {
			CoolAccounts.Account account = list.get(i);
			button(account.name, x, y, 176, () -> {
				busy = true;
				status = "Signing in...";
				CoolAccounts.switchTo(account, listener(++attempt));
				clearAndInit();
			});
			button("X", x + 180, y, 20, () -> {
				CoolAccounts.remove(account);
				clearAndInit();
			});
			y += 24;
		}
		if (pages > 1) {
			button("Next page (" + (page + 1) + "/" + pages + ")", x, y, 200, () -> {
				page = (page + 1) % pages;
				clearAndInit();
			});
			y += 24;
		}
		button("+ Add account", x, y, 200, this::add);
		button("Change client ID", x, y + 24, 200, () -> {
			CoolAccounts.data().clientId = "";
			CoolAccounts.save();
			clearAndInit();
		});
	}

	private void button(String label, int x, int y, int w, Runnable action) {
		this.addDrawableChild(ButtonWidget.builder(Text.literal(label), b -> action.run()).dimensions(x, y, w, 20).build());
	}

	private void add() {
		busy = true;
		status = "Asking Microsoft for a code...";
		int mine = ++attempt;
		CoolAccounts.addAccount((c, url) -> this.client.execute(() -> {
			if (mine == attempt) {
				code = c;
				website = url;
				status = "Enter this code on the Microsoft website";
				clearAndInit();
			}
		}), () -> mine != attempt, listener(mine));
		clearAndInit();
	}

	private java.util.function.BiConsumer<String, Boolean> listener(int mine) {
		return (message, done) -> this.client.execute(() -> {
			if (mine != attempt) {
				return;
			}
			status = message;
			if (done) {
				busy = false;
				code = null;
				clearAndInit();
			}
		});
	}

	private void cancel() {
		attempt++;
		busy = false;
		code = null;
		status = "";
		clearAndInit();
	}

	@Override
	public void render(DrawContext context, int mouseX, int mouseY, float delta) {
		super.render(context, mouseX, mouseY, delta);
		int cx = this.width / 2;
		context.drawCenteredTextWithShadow(this.textRenderer, this.title, cx, 14, 0xFFFFFFFF);
		context.drawCenteredTextWithShadow(this.textRenderer, "Current: " + this.client.getSession().getUsername(), cx, 28, 0xFF9AA3B8);
		if (code != null) {
			context.drawCenteredTextWithShadow(this.textRenderer, code, cx, 68, 0xFF4ADE80);
		} else if (!busy && CoolAccounts.data().clientId.isBlank()) {
			context.drawCenteredTextWithShadow(this.textRenderer, "Azure client ID (needed once)", cx, 78, 0xFFFFFFFF);
		}
		context.drawCenteredTextWithShadow(this.textRenderer, status, cx, this.height - 42, 0xFFFACC15);
	}

	@Override
	public void close() {
		attempt++;
		this.client.setScreen(parent);
	}
}
