package dev.pane;

import java.awt.BasicStroke;
import java.awt.Graphics2D;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;

/** Icons of the client mods and their settings: one line style, on a 16x16 grid. */
final class PaneModIcons {
	private PaneModIcons() {
	}

	static boolean paint(Graphics2D g, String name) {
		g.setStroke(new BasicStroke(1.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
		switch (name) {
			case "snap" -> {
				path(g, false, 3, 2.5, 3, 9, 4.5, 12.5, 8, 14, 11.5, 12.5, 13, 9, 13, 2.5);
				path(g, false, 6.5, 2.5, 6.5, 9, 8, 10.5, 9.5, 9, 9.5, 2.5);
				path(g, false, 3, 5.5, 6.5, 5.5);
				path(g, false, 9.5, 5.5, 13, 5.5);
			}
			case "paste" -> {
				path(g, true, 3, 3.5, 13, 3.5, 13, 14.5, 3, 14.5);
				path(g, true, 5.8, 1.5, 10.2, 1.5, 10.2, 5, 5.8, 5);
				path(g, false, 5.5, 9, 10.5, 9);
				path(g, false, 5.5, 11.8, 10.5, 11.8);
			}
			case "leave" -> {
				path(g, false, 9, 2, 2.5, 2, 2.5, 14, 9, 14);
				path(g, false, 6, 8, 14, 8);
				path(g, false, 11, 5, 14, 8, 11, 11);
			}
			case "m_layers" -> {
				path(g, true, 8, 1.8, 14.5, 5.2, 8, 8.6, 1.5, 5.2);
				path(g, false, 1.5, 8.2, 8, 11.6, 14.5, 8.2);
				path(g, false, 1.5, 11.2, 8, 14.6, 14.5, 11.2);
			}
			case "m_fps" -> {
				g.draw(new Arc2D.Double(1.8, 2.8, 12.4, 12.4, -20, 220, Arc2D.OPEN));
				line(g, 8, 9, 11, 5.8);
				dot(g, 8, 9, 1.4);
			}
			case "m_coords" -> {
				Path2D p = new Path2D.Double();
				p.moveTo(8, 14.5);
				p.curveTo(1.6, 7.8, 3, 1.6, 8, 1.6);
				p.curveTo(13, 1.6, 14.4, 7.8, 8, 14.5);
				g.draw(p);
				circle(g, 8, 6.3, 1.9);
			}
			case "m_ping" -> {
				dot(g, 8, 12.6, 1.5);
				g.draw(new Arc2D.Double(4, 8.6, 8, 8, 45, 90, Arc2D.OPEN));
				g.draw(new Arc2D.Double(0.8, 5.4, 14.4, 14.4, 45, 90, Arc2D.OPEN));
				g.draw(new Arc2D.Double(-2.4, 2.2, 20.8, 20.8, 52, 76, Arc2D.OPEN));
			}
			case "m_cps" -> {
				round(g, 4, 4.2, 8, 10.6, 4);
				line(g, 8, 4.4, 8, 8);
				line(g, 8, 0.8, 8, 1.8);
				line(g, 3.2, 1.8, 4, 2.6);
				line(g, 12.8, 1.8, 12, 2.6);
			}
			case "m_keys" -> {
				round(g, 5.6, 2, 4.8, 5.2, 1.2);
				round(g, 0.8, 8.8, 4.2, 5.2, 1.2);
				round(g, 5.9, 8.8, 4.2, 5.2, 1.2);
				round(g, 11, 8.8, 4.2, 5.2, 1.2);
			}
			case "m_armor" -> {
				path(g, true, 2, 4, 5.2, 2, 6, 4.2, 10, 4.2, 10.8, 2, 14, 4, 13.4, 7.6, 11.8, 7.2, 11.8, 14, 4.2, 14,
					4.2, 7.2, 2.6, 7.6);
			}
			case "m_effects" -> {
				path(g, false, 6.4, 2, 6.4, 6, 3, 11.4, 3.6, 13.4, 5, 14.2, 11, 14.2, 12.4, 13.4, 13, 11.4, 9.6, 6,
					9.6, 2);
				line(g, 5.2, 2, 10.8, 2);
				line(g, 4.6, 10, 11.4, 10);
			}
			case "m_arrows" -> {
				line(g, 3, 13, 12.5, 3.5);
				path(g, false, 8.4, 2.6, 13.4, 2.6, 13.4, 7.6);
				path(g, false, 1.8, 10.4, 4.2, 11.8, 5.6, 14.2);
			}
			case "slot_helmet" -> {
				// dome with the opening for the face
				Path2D.Double p = new Path2D.Double();
				p.moveTo(2.5, 13);
				p.lineTo(2.5, 8);
				p.curveTo(2.5, 1, 13.5, 1, 13.5, 8);
				p.lineTo(13.5, 13);
				p.lineTo(10.5, 13);
				p.lineTo(10.5, 9);
				p.lineTo(5.5, 9);
				p.lineTo(5.5, 13);
				p.closePath();
				g.draw(p);
			}
			case "slot_chestplate" -> path(g, true, 5.5, 2, 2, 3.8, 1.5, 8, 4, 8.5, 4, 14, 12, 14, 12, 8.5, 14.5, 8,
				14, 3.8, 10.5, 2, 8, 4);
			case "slot_leggings" -> path(g, true, 3.5, 2, 12.5, 2, 13, 14.5, 9.5, 14.5, 8, 7, 6.5, 14.5, 3, 14.5);
			case "slot_boots" -> {
				path(g, true, 2.5, 3.5, 6.3, 3.5, 6.3, 13, 1.5, 13, 1.5, 10.5, 2.5, 9.8);
				path(g, true, 13.5, 3.5, 9.7, 3.5, 9.7, 13, 14.5, 13, 14.5, 10.5, 13.5, 9.8);
			}
			case "slot_sword" -> {
				path(g, true, 14, 2, 14, 4.8, 7, 11.8, 4.2, 9, 11.2, 2);
				line(g, 2.8, 7.6, 8.4, 13.2);
				line(g, 4.4, 11.6, 2, 14);
			}
			case "slot_shield" -> {
				Path2D.Double p = new Path2D.Double();
				p.moveTo(2.5, 2.5);
				p.lineTo(13.5, 2.5);
				p.lineTo(13.5, 8);
				p.curveTo(13.5, 11.5, 10.5, 13.5, 8, 14.5);
				p.curveTo(5.5, 13.5, 2.5, 11.5, 2.5, 8);
				p.closePath();
				g.draw(p);
			}
			case "m_totems" -> {
				circle(g, 8, 4.2, 2.8);
				path(g, false, 2, 7, 5.2, 9, 5.2, 14.4, 10.8, 14.4, 10.8, 9, 14, 7);
				dot(g, 8, 11, 1.2);
			}
			case "m_zoom" -> {
				circle(g, 6.8, 6.8, 4.8);
				line(g, 10.4, 10.4, 14.2, 14.2);
				line(g, 4.8, 6.8, 8.8, 6.8);
				line(g, 6.8, 4.8, 6.8, 8.8);
			}
			case "m_fullbright", "color" -> {
				circle(g, 8, 8, 3.2);
				for (int i = 0; i < 8; i++) {
					double a = Math.PI * i / 4;
					line(g, 8 + 5.3 * Math.cos(a), 8 + 5.3 * Math.sin(a), 8 + 6.8 * Math.cos(a), 8 + 6.8 * Math.sin(a));
				}
			}
			case "m_food" -> {
				circle(g, 6.2, 6.2, 4.4);
				line(g, 9.4, 9.4, 12.4, 12.4);
				circle(g, 13.6, 12.2, 1.2);
				circle(g, 12.2, 13.6, 1.2);
			}
			case "m_smelt" -> {
				java.awt.geom.Path2D p = new java.awt.geom.Path2D.Double();
				p.moveTo(8, 1.4);
				p.curveTo(9, 5, 13.2, 6.4, 13.2, 10);
				p.curveTo(13.2, 13, 10.8, 14.8, 8, 14.8);
				p.curveTo(5.2, 14.8, 2.8, 13, 2.8, 10);
				p.curveTo(2.8, 7.6, 4.4, 6.4, 5.2, 5);
				p.curveTo(6, 6.6, 6.6, 7, 7.2, 7.2);
				p.curveTo(8.4, 5.8, 8.4, 3.6, 8, 1.4);
				g.draw(p);
			}
			case "m_radar" -> {
				round(g, 4.4, 1.6, 7.2, 7.2, 1.4);
				dot(g, 6.6, 5, 0.8);
				dot(g, 9.4, 5, 0.8);
				line(g, 1.4, 12.6, 14.6, 12.6);
				line(g, 8, 10.8, 8, 14.4);
			}
			case "m_peek" -> {
				path(g, true, 1.8, 3.6, 5.8, 2, 10.2, 3.8, 14.2, 2.2, 14.2, 12.4, 10.2, 14, 5.8, 12.2, 1.8, 13.8);
				line(g, 5.8, 2.2, 5.8, 12);
				line(g, 10.2, 4, 10.2, 13.8);
			}
			case "m_vitals" -> {
				path(g, true, 8, 9.4, 3.4, 5, 3.4, 2.8, 5.2, 1.6, 8, 3.4, 10.8, 1.6, 12.6, 2.8, 12.6, 5);
				round(g, 1.4, 11.6, 13.2, 3, 1.2);
				line(g, 3.2, 13.1, 9, 13.1);
			}
			case "m_box" -> {
				round(g, 2, 2.2, 12, 4.6, 1.2);
				path(g, false, 3, 7, 3, 14, 13, 14, 13, 7);
				line(g, 6.4, 9.6, 9.6, 9.6);
			}
			case "m_lowfire" -> {
				path(g, false, 2, 12, 4, 8, 6, 11, 8, 5, 10, 11, 12, 8, 14, 12);
				line(g, 2, 14.2, 14, 14.2);
			}
			case "m_lowshield" -> {
				path(g, true, 3, 2, 13, 2, 13, 8.6, 8, 14.4, 3, 8.6);
				path(g, false, 5.6, 6.4, 8, 9, 10.4, 6.4);
			}
			case "m_chattime" -> {
				circle(g, 8, 8, 6.2);
				path(g, false, 8, 4.6, 8, 8, 10.6, 9.6);
			}
			case "m_crosshair" -> {
				line(g, 8, 1.6, 8, 5.6);
				line(g, 8, 10.4, 8, 14.4);
				line(g, 1.6, 8, 5.6, 8);
				line(g, 10.4, 8, 14.4, 8);
				dot(g, 8, 8, 0.9);
			}
			case "m_avatars" -> {
				path(g, true, 1.8, 2, 14.2, 2, 14.2, 11.6, 7.4, 11.6, 3.6, 14.6, 4.2, 11.6, 1.8, 11.6);
				dot(g, 5.6, 6, 1);
				dot(g, 10.4, 6, 1);
				line(g, 6, 8.8, 10, 8.8);
			}
			case "m_warnings" -> {
				path(g, true, 8, 2, 15, 13.8, 1, 13.8);
				line(g, 8, 6.4, 8, 9.4);
				dot(g, 8, 11.8, 0.9);
			}
			case "m_editor" -> {
				round(g, 1.5, 2.5, 13, 11, 2);
				round(g, 4, 5, 4, 3, 0.6);
				round(g, 8.6, 9, 3.4, 2.2, 0.6);
			}
			case "size" -> {
				path(g, false, 9.6, 2.4, 13.6, 2.4, 13.6, 6.4);
				path(g, false, 6.4, 13.6, 2.4, 13.6, 2.4, 9.6);
				line(g, 13.4, 2.6, 2.6, 13.4);
			}
			case "style" -> {
				round(g, 2, 2, 5, 12, 1.4);
				round(g, 9.4, 2, 4.6, 5, 1.4);
				round(g, 9.4, 9.4, 4.6, 4.6, 1.4);
			}
			case "background" -> {
				round(g, 1.8, 3.5, 12.4, 9, 2.2);
				line(g, 5, 8, 11, 8);
			}
			case "compass" -> {
				circle(g, 8, 8, 6.4);
				path(g, true, 11, 5, 9.4, 9.4, 5, 11, 6.6, 6.6);
			}
			case "biome" -> {
				path(g, true, 8, 1.6, 12.4, 7.4, 10.2, 7.4, 13.6, 11.6, 2.4, 11.6, 5.8, 7.4, 3.6, 7.4);
				line(g, 8, 11.8, 8, 14.6);
			}
			case "key" -> {
				round(g, 1.6, 3.4, 12.8, 9.2, 2);
				line(g, 4.4, 6.4, 4.6, 6.4);
				line(g, 7.9, 6.4, 8.1, 6.4);
				line(g, 11.4, 6.4, 11.6, 6.4);
				line(g, 5, 9.6, 11, 9.6);
			}
			case "mode" -> {
				round(g, 1.4, 4.4, 13.2, 7.2, 3.6);
				dot(g, 10.8, 8, 2.2);
			}
			case "distance" -> {
				line(g, 2, 8, 14, 8);
				path(g, false, 4.6, 5.2, 1.8, 8, 4.6, 10.8);
				path(g, false, 11.4, 5.2, 14.2, 8, 11.4, 10.8);
			}
			case "sound" -> {
				path(g, true, 2, 6, 4.6, 6, 8.2, 2.8, 8.2, 13.2, 4.6, 10, 2, 10);
				g.draw(new Arc2D.Double(6.4, 4.4, 7.2, 7.2, -55, 110, Arc2D.OPEN));
			}
			case "search" -> {
				circle(g, 6.8, 6.8, 4.6);
				line(g, 10.3, 10.3, 14, 14);
			}
			case "undo" -> {
				path(g, false, 6, 2.6, 2.6, 6, 6, 9.4);
				Path2D p = new Path2D.Double();
				p.moveTo(2.8, 6);
				p.lineTo(9.4, 6);
				p.curveTo(15.2, 6, 15.2, 13.6, 9.4, 13.6);
				p.lineTo(6.6, 13.6);
				g.draw(p);
			}
			case "reset" -> {
				g.draw(new Arc2D.Double(2.4, 2.4, 11.2, 11.2, 140, -290, Arc2D.OPEN));
				path(g, false, 2.4, 1.8, 3.4, 5.2, 6.8, 4.4);
			}
			default -> {
				return false;
			}
		}
		return true;
	}

	private static void line(Graphics2D g, double x1, double y1, double x2, double y2) {
		g.draw(new Line2D.Double(x1, y1, x2, y2));
	}

	private static void circle(Graphics2D g, double cx, double cy, double r) {
		g.draw(new Ellipse2D.Double(cx - r, cy - r, 2 * r, 2 * r));
	}

	private static void dot(Graphics2D g, double cx, double cy, double r) {
		g.fill(new Ellipse2D.Double(cx - r, cy - r, 2 * r, 2 * r));
	}

	private static void round(Graphics2D g, double x, double y, double w, double h, double r) {
		g.draw(new RoundRectangle2D.Double(x, y, w, h, 2 * r, 2 * r));
	}

	private static void path(Graphics2D g, boolean closed, double... xy) {
		Path2D.Double p = new Path2D.Double();
		p.moveTo(xy[0], xy[1]);
		for (int i = 2; i < xy.length; i += 2) {
			p.lineTo(xy[i], xy[i + 1]);
		}
		if (closed) {
			p.closePath();
		}
		g.draw(p);
	}
}
