package dev.pane;

/** What a vanilla slider tells about itself, added to it by a mixin. */
public interface PaneSlider {
	/** True while its value is being changed. */
	boolean pane$adjusting();
}
