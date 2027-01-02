package dev.pane;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Arc2D;
import java.awt.geom.Area;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;

final class PaneIcons {
	private static final Color FULL = Color.WHITE;
	private static final Color SOFT = new Color(255, 255, 255, 150);

	private PaneIcons() {
	}

	static BufferedImage render(String name, int size) {
		BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = img.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
		g.scale(size / 16.0, size / 16.0);
		g.setColor(FULL);
		switch (name) {
			case "person" -> person(g);
			case "next" -> skip(g, false);
			case "prev" -> skip(g, true);
			case "chat" -> chat(g);
			case "play" -> play(g);
			case "bell" -> bell(g);
			case "friends" -> friends(g);
			case "gear" -> gear(g);
			case "fullscreen" -> fullscreen(g);
			case "power" -> power(g);
			case "restart" -> restart(g);
			case "camera" -> camera(g);
			case "speaker" -> speaker(g, false);
			case "muted" -> speaker(g, true);
			case "note" -> note(g);
			case "pause" -> pause(g);
			case "shuffle" -> strokes(g, new double[] {2, 4.5, 4.8, 4.5, 10.2, 11.5, 13.5, 11.5},
				new double[] {2, 11.5, 4.8, 11.5, 10.2, 4.5, 13.5, 4.5}, new double[] {11.8, 2.6, 13.8, 4.5, 11.8, 6.4},
				new double[] {11.8, 9.6, 13.8, 11.5, 11.8, 13.4});
			case "repeat" -> strokes(g, new double[] {3, 8, 3, 6, 4.5, 4.5, 13, 4.5},
				new double[] {13, 8, 13, 10, 11.5, 11.5, 3, 11.5}, new double[] {11, 2.4, 13.2, 4.5, 11, 6.6},
				new double[] {5, 9.4, 2.8, 11.5, 5, 13.6});
			case "globe" -> globe(g);
			case "download" -> strokes(g, new double[] {8, 2, 8, 10}, new double[] {4.5, 7, 8, 10.5, 11.5, 7},
				new double[] {3, 13.5, 13, 13.5});
			case "check" -> strokes(g, new double[] {3, 8.5, 6.5, 12, 13, 4.5});
			case "cross" -> strokes(g, new double[] {4, 4, 12, 12}, new double[] {12, 4, 4, 12});
			case "warn" -> strokes(g, new double[] {8, 3, 8, 9}, new double[] {8, 13, 8, 13.1});
			case "info" -> strokes(g, new double[] {8, 7, 8, 13}, new double[] {8, 3, 8, 3.1});
			case "copy" -> strokes(g, new double[] {6, 5, 13, 5, 13, 14, 6, 14, 6, 5}, new double[] {3, 11, 3, 2, 10, 2});
			case "back" -> strokes(g, new double[] {13, 8, 3, 8}, new double[] {7, 4, 3, 8, 7, 12});
			case "v_list" -> strokes(g, new double[] {3, 4, 13, 4}, new double[] {3, 8, 13, 8}, new double[] {3, 12, 13, 12});
			case "v_grid" -> {
				for (double[] p : new double[][] {{5, 5}, {11, 5}, {5, 11}, {11, 11}}) {
					g.fill(oval(p[0], p[1], 2.3));
				}
			}
			case "v_gallery" -> strokes(g, new double[] {2.5, 3, 13.5, 3, 13.5, 13, 2.5, 13, 2.5, 3},
				new double[] {3.5, 11.5, 6.5, 8, 9, 10.5, 10.5, 9, 12.5, 11.5});
			case "plus" -> strokes(g, new double[] {8, 3, 8, 13}, new double[] {3, 8, 13, 8});
			case "minus" -> strokes(g, new double[] {3.5, 8, 12.5, 8});
			case "bin" -> strokes(g, new double[] {3, 4.5, 13, 4.5}, new double[] {6, 4, 6, 2.5, 10, 2.5, 10, 4},
				new double[] {4.5, 5, 5.2, 13.5, 10.8, 13.5, 11.5, 5});
			case "grip" -> {
				for (double x : new double[] {5.5, 10.5}) {
					for (double y : new double[] {3.5, 8, 12.5}) {
						g.fill(oval(x, y, 1.4));
					}
				}
			}
			case "up" -> strokes(g, new double[] {3.5, 10, 8, 5.5, 12.5, 10});
			case "down" -> strokes(g, new double[] {3.5, 6, 8, 10.5, 12.5, 6});
			case "left" -> strokes(g, new double[] {10, 3.5, 5.5, 8, 10, 12.5});
			case "right" -> strokes(g, new double[] {6, 3.5, 10.5, 8, 6, 12.5});
			case "folder" -> strokes(g, new double[] {2, 13, 2, 3.5, 6.5, 3.5, 8, 5.5, 14, 5.5, 14, 13, 2, 13});
			case "update" -> strokes(g, new double[] {13, 7, 11.5, 4.5, 8, 3, 4.5, 4.5, 3, 8, 4.5, 11.5, 8, 13, 11.5, 11.5},
				new double[] {13, 2.5, 13, 7, 8.5, 7});
			case "grid" -> strokes(g, new double[] {3, 3, 6.5, 3, 6.5, 6.5, 3, 6.5, 3, 3},
				new double[] {9.5, 3, 13, 3, 13, 6.5, 9.5, 6.5, 9.5, 3}, new double[] {3, 9.5, 6.5, 9.5, 6.5, 13, 3, 13, 3, 9.5},
				new double[] {9.5, 9.5, 13, 9.5, 13, 13, 9.5, 13, 9.5, 9.5});
			default -> {
				if (!PaneModIcons.paint(g, name)) {
					g.fill(oval(8, 8, 6));
				}
			}
		}
		g.dispose();
		return img;
	}

	private static Ellipse2D oval(double cx, double cy, double r) {
		return new Ellipse2D.Double(cx - r, cy - r, 2 * r, 2 * r);
	}

	private static RoundRectangle2D box(double x, double y, double w, double h, double r) {
		return new RoundRectangle2D.Double(x, y, w, h, 2 * r, 2 * r);
	}

	private static void stroke(Graphics2D g, float width) {
		g.setStroke(new BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
	}

	private static void line(Graphics2D g, double x1, double y1, double x2, double y2) {
		g.draw(new Line2D.Double(x1, y1, x2, y2));
	}

	/** Poly-lines as x, y pairs. */
	private static void strokes(Graphics2D g, double[]... paths) {
		stroke(g, 1.8f);
		for (double[] p : paths) {
			for (int i = 0; i + 3 < p.length; i += 2) {
				line(g, p[i], p[i + 1], p[i + 2], p[i + 3]);
			}
		}
	}

	private static void chat(Graphics2D g) {
		Area a = new Area(box(1.2, 2.2, 13.6, 9.8, 3.2));
		Path2D tail = new Path2D.Double();
		tail.moveTo(3.6, 10.6);
		tail.lineTo(3.0, 14.6);
		tail.lineTo(7.6, 11.6);
		tail.closePath();
		a.add(new Area(tail));
		for (double x : new double[] {4.8, 8.0, 11.2}) {
			a.subtract(new Area(oval(x, 7.1, 1.05)));
		}
		g.fill(a);
	}

	private static void play(Graphics2D g) {
		Path2D p = new Path2D.Double();
		// placed between the middle of its box and its centre of weight, so it looks centred
		p.moveTo(4.6, 3.0);
		p.lineTo(12.6, 8.0);
		p.lineTo(4.6, 13.0);
		p.closePath();
		g.fill(p);
		stroke(g, 1.4f);
		g.draw(p);
	}

	private static void bell(Graphics2D g) {
		Path2D p = new Path2D.Double();
		p.moveTo(8, 2.4);
		p.curveTo(5.2, 2.4, 3.9, 4.5, 3.9, 6.9);
		p.curveTo(3.9, 9.4, 3.2, 10.5, 2.3, 11.4);
		p.curveTo(1.9, 11.9, 2.2, 12.5, 2.9, 12.5);
		p.lineTo(13.1, 12.5);
		p.curveTo(13.8, 12.5, 14.1, 11.9, 13.7, 11.4);
		p.curveTo(12.8, 10.5, 12.1, 9.4, 12.1, 6.9);
		p.curveTo(12.1, 4.5, 10.8, 2.4, 8, 2.4);
		p.closePath();
		g.fill(p);
		g.fill(oval(8, 2.0, 1.1));
		g.fill(new Arc2D.Double(6.2, 11.7, 3.6, 3.4, 180, 180, Arc2D.CHORD));
		g.setComposite(AlphaComposite.Clear);
		stroke(g, 0.8f);
		g.draw(new Arc2D.Double(5.4, 4.0, 4.6, 5.0, 100, 70, Arc2D.OPEN));
	}

	private static void person(Graphics2D g, double cx, double headY, double headR, double halfW, double top) {
		g.fill(oval(cx, headY, headR));
		Path2D p = new Path2D.Double();
		p.moveTo(cx - halfW, 13.8);
		p.curveTo(cx - halfW, top - 1.0, cx + halfW, top - 1.0, cx + halfW, 13.8);
		p.closePath();
		g.fill(p);
	}

	private static void friends(Graphics2D g) {
		g.setColor(SOFT);
		person(g, 11.4, 5.4, 2.1, 3.9, 9.6);
		g.setComposite(AlphaComposite.Clear);
		stroke(g, 1.8f);
		g.draw(oval(5.9, 5.0, 2.7));
		g.fill(box(0.2, 8.2, 11.6, 7, 4));
		g.setComposite(AlphaComposite.SrcOver);
		g.setColor(FULL);
		person(g, 5.9, 5.0, 2.7, 4.8, 9.2);
	}

	private static void gear(Graphics2D g) {
		Area a = new Area(oval(8, 8, 5.0));
		for (int i = 0; i < 8; i++) {
			Area tooth = new Area(box(6.7, 0.9, 2.6, 3.6, 0.7));
			tooth.transform(java.awt.geom.AffineTransform.getRotateInstance(i * Math.PI / 4, 8, 8));
			a.add(tooth);
		}
		a.subtract(new Area(oval(8, 8, 2.5)));
		g.fill(a);
		g.setColor(SOFT);
		g.fill(oval(8, 8, 1.0));
	}

	private static void fullscreen(Graphics2D g) {
		stroke(g, 1.6f);
		double[][] corners = {{2.2, 2.2, 1, 1}, {13.8, 2.2, -1, 1}, {2.2, 13.8, 1, -1}, {13.8, 13.8, -1, -1}};
		for (double[] c : corners) {
			Path2D p = new Path2D.Double();
			p.moveTo(c[0], c[1] + c[3] * 3.6);
			p.lineTo(c[0], c[1]);
			p.lineTo(c[0] + c[2] * 3.6, c[1]);
			g.draw(p);
		}
		g.setColor(SOFT);
		g.fill(box(5.6, 5.6, 4.8, 4.8, 1.1));
	}

	private static void power(Graphics2D g) {
		stroke(g, 1.7f);
		g.draw(new Arc2D.Double(2.4, 3.0, 11.2, 11.2, 125, 290, Arc2D.OPEN));
		line(g, 8, 1.6, 8, 7.6);
	}

	private static void camera(Graphics2D g) {
		Area a = new Area(box(1.2, 4.2, 13.6, 9.6, 2.2));
		a.add(new Area(box(4.9, 2.2, 6.2, 3.6, 1.2)));
		a.subtract(new Area(oval(8, 9.0, 3.5)));
		a.subtract(new Area(oval(12.5, 6.4, 0.8)));
		g.fill(a);
		stroke(g, 1.0f);
		g.draw(oval(8, 9.0, 2.0));
		g.setColor(SOFT);
		g.fill(oval(8, 9.0, 0.9));
	}

	private static void speaker(Graphics2D g, boolean muted) {
		Path2D p = new Path2D.Double();
		p.moveTo(1.6, 5.9);
		p.lineTo(4.2, 5.9);
		p.lineTo(8.2, 2.6);
		p.lineTo(8.2, 13.4);
		p.lineTo(4.2, 10.1);
		p.lineTo(1.6, 10.1);
		p.closePath();
		g.fill(p);
		stroke(g, 0.8f);
		g.draw(p);
		stroke(g, 1.4f);
		if (muted) {
			line(g, 10.4, 5.8, 14.6, 10.2);
			line(g, 14.6, 5.8, 10.4, 10.2);
		} else {
			g.draw(new Arc2D.Double(6.8, 5.0, 5.0, 6.0, -55, 110, Arc2D.OPEN));
			g.draw(new Arc2D.Double(5.4, 2.4, 9.4, 11.2, -52, 104, Arc2D.OPEN));
		}
	}

	private static void note(Graphics2D g) {
		g.fill(oval(4.6, 12.0, 2.4));
		g.fill(oval(11.6, 10.6, 2.4));
		g.fill(new Rectangle2D.Double(5.8, 3.6, 1.2, 8.4));
		g.fill(new Rectangle2D.Double(12.8, 2.2, 1.2, 8.4));
		Path2D p = new Path2D.Double();
		p.moveTo(5.8, 3.6);
		p.lineTo(14.0, 2.0);
		p.lineTo(14.0, 4.6);
		p.lineTo(5.8, 6.2);
		p.closePath();
		g.fill(p);
	}

	/** A round arrow, clockwise, with a solid head. */
	private static void restart(Graphics2D g) {
		stroke(g, 1.7f);
		// open at the top right, where the head sits
		g.draw(new Arc2D.Double(2.8, 3.0, 10.4, 10.4, 90, 300, Arc2D.OPEN));
		Path2D.Double head = new Path2D.Double();
		head.moveTo(7.4, 0.6);
		head.lineTo(11.2, 3.0);
		head.lineTo(7.4, 5.4);
		head.closePath();
		g.fill(head);
		stroke(g, 0.8f);
		g.draw(head);
	}

	private static void pause(Graphics2D g) {
		g.fill(box(3.6, 2.8, 3.2, 10.4, 1.1));
		g.fill(box(9.2, 2.8, 3.2, 10.4, 1.1));
	}

	private static void globe(Graphics2D g) {
		stroke(g, 1.1f);
		g.draw(oval(8, 8, 6.4));
		g.draw(new Ellipse2D.Double(5.0, 1.6, 6.0, 12.8));
		line(g, 1.6, 8, 14.4, 8);
		// the ends lie on the circle itself, so nothing sticks out of it
		g.draw(new java.awt.geom.QuadCurve2D.Double(2.93, 4.1, 8, 6.9, 13.07, 4.1));
		g.draw(new java.awt.geom.QuadCurve2D.Double(2.93, 11.9, 8, 9.1, 13.07, 11.9));
	}

	private static void skip(Graphics2D g, boolean back) {
		if (back) {
			g.translate(16, 0);
			g.scale(-1, 1);
		}
		Path2D.Double p = new Path2D.Double();
		p.moveTo(3, 3);
		p.lineTo(11, 8);
		p.lineTo(3, 13);
		p.closePath();
		g.fill(p);
		g.fill(new RoundRectangle2D.Double(11, 3, 2.4, 10, 1.2, 1.2));
	}

	private static void person(Graphics2D g) {
		stroke(g, 1.15f);
		g.draw(oval(8, 5.0, 2.9));
		Path2D p = new Path2D.Double();
		p.moveTo(2.4, 14.2);
		p.curveTo(2.6, 11.0, 4.8, 9.8, 8.0, 9.8);
		p.curveTo(11.2, 9.8, 13.4, 11.0, 13.6, 14.2);
		g.draw(p);
	}

	private static void face(Graphics2D g, int rgb, double... xy) {
		Path2D.Double p = new Path2D.Double();
		p.moveTo(xy[0], xy[1]);
		for (int i = 2; i < xy.length; i += 2) {
			p.lineTo(xy[i], xy[i + 1]);
		}
		p.closePath();
		g.setColor(new Color(rgb));
		g.fill(p);
	}
}
