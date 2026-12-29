package de.kortty.ui;

import com.google.gson.Gson;

import de.kortty.KorTTYApplication;
import de.kortty.core.*;
import de.kortty.model.*;

import javafx.animation.PauseTransition;
import javafx.embed.swing.SwingFXUtils;
import javafx.geometry.*;
import javafx.scene.*;
import javafx.scene.control.*;
import javafx.scene.image.ImageView;
import javafx.scene.layout.*;
import javafx.scene.paint.*;
import javafx.scene.shape.*;
import javafx.scene.text.Text;
import javafx.stage.*;
import javafx.util.Duration;

import java.io.*;
import java.lang.reflect.*;
import java.nio.file.*;
import java.util.*;

import javax.imageio.ImageIO;

class DocSceneExport {
    static final String LANGUAGE = System.getProperty("kortty.screenshot.lang", "de");

    static String demo(String german, String english) {
        return LANGUAGE.equals("de") ? german : english;
    }

    static KorTTYApplication app;
    static Stage owner;
    static MainWindow main;
    static java.nio.file.Path out = Paths.get(System.getProperty("kortty.doc.output"));
    static Object dialog;

    static Object get(Object o, String field) throws Exception {
        var f = o.getClass().getDeclaredField(field);
        f.setAccessible(true);
        return f.get(o);
    }

    static void call(Object o, String name, Object... args) throws Exception {
        for (var m : o.getClass().getDeclaredMethods())
            if (m.getName().equals(name) && m.getParameterCount() == args.length) {
                m.setAccessible(true);
                m.invoke(o, args);
                return;
            }
        throw new NoSuchMethodException(name);
    }

    static void later(int ms, Runnable r) {
        var t = new PauseTransition(Duration.millis(ms));
        t.setOnFinished(e -> r.run());
        t.play();
    }

    static List<Object> nodes;
    static double ox, oy;

    static String paint(Paint c) {
        if (c instanceof LinearGradient g) c = g.getStops().get(0).getColor();
        if (c instanceof Color p) return "#" + p.toString().substring(2);
        return "none";
    }

    static void scan(Node n) {
        if (!n.isVisible() || n.getOpacity() < .01) return;
        var b = n.localToScene(n.getLayoutBounds());
        double x = b.getMinX() - ox, y = b.getMinY() - oy, w = b.getWidth(), h = b.getHeight();
        var sty = n.getStyleClass().toString();
        if (n.getOpacity() < 1) nodes.add(new Object[] {"alpha", n.getOpacity()});
        var clip = n.getClip();
        if (clip != null) {
            var cb = n.localToScene(clip.getBoundsInParent());
            nodes.add(
                    new Object[] {
                        "clip", cb.getMinX() - ox, cb.getMinY() - oy, cb.getWidth(), cb.getHeight()
                    });
        }
        if (n.getId() != null && w > 0 && h > 0)
            nodes.add(new Object[] {"id", x, y, w, h, n.getId()});
        if (n instanceof Region r && w > 0 && h > 0) {
            var back = r.getBackground();
            if (back != null)
                for (var f : back.getFills()) {
                    var i = f.getInsets();
                    String c = paint(f.getFill());
                    if (c.endsWith("00")) continue;
                    nodes.add(
                            new Object[] {
                                "r",
                                x + i.getLeft(),
                                y + i.getTop(),
                                w - i.getLeft() - i.getRight(),
                                h - i.getTop() - i.getBottom(),
                                c,
                                f.getRadii().getTopLeftHorizontalRadius(),
                                sty
                            });
                }
            if (r.getBorder() != null)
                for (var br : r.getBorder().getStrokes())
                    nodes.add(
                            new Object[] {
                                "b",
                                x,
                                y,
                                w,
                                h,
                                paint(br.getTopStroke()),
                                br.getRadii().getTopLeftHorizontalRadius(),
                                sty
                            });
            if (n instanceof Control)
                nodes.add(
                        new Object[] {
                            "c", x, y, w, h, n.getClass().getSimpleName(), sty, n.getId()
                        });
            if (r.getShape() != null) nodes.add(new Object[] {"s", x, y, w, h, sty});
        }
        if (n instanceof SVGPath svg) {
            var m = svg.getLocalToSceneTransform();
            nodes.add(
                    new Object[] {
                        "path",
                        m.getMxx(),
                        m.getMyx(),
                        m.getMxy(),
                        m.getMyy(),
                        m.getTx() - ox,
                        m.getTy() - oy,
                        svg.getContent(),
                        paint(svg.getFill()),
                        paint(svg.getStroke()),
                        svg.getStrokeWidth()
                    });
        }
        if (n instanceof javafx.scene.canvas.Canvas || n instanceof javafx.scene.web.WebView) {
            if (w > 2 && h > 2 && w < 2300 && h < 1700) {
                var sp = new SnapshotParameters();
                sp.setFill(Color.TRANSPARENT);
                var im = n.snapshot(sp, null);
                String file = "paint" + Integer.toHexString(Arrays.hashCode(pixels(im))) + ".png";
                try {
                    ImageIO.write(
                            SwingFXUtils.fromFXImage(im, null), "png", out.resolve(file).toFile());
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
                nodes.add(new Object[] {"i", x, y, w, h, file});
            }
        }
        if (n instanceof Shape sh && !(sh instanceof SVGPath) && !(sh instanceof Text)) {
            var m = n.getLocalToSceneTransform();
            String d = shape(sh);
            if (!d.isEmpty())
                nodes.add(
                        new Object[] {
                            "path",
                            m.getMxx(),
                            m.getMyx(),
                            m.getMxy(),
                            m.getMyy(),
                            m.getTx() - ox,
                            m.getTy() - oy,
                            d,
                            paint(sh.getFill()),
                            paint(sh.getStroke()),
                            sh.getStrokeWidth()
                        });
        }
        if (n instanceof Text t && !t.getText().isBlank()) {
            if (t.getWrappingWidth() > 0 && t.getText().length() < 3000) {
                String str = t.getText();
                int start = 0;
                for (int k = 1; k <= str.length(); k++) {
                    if (k == str.length()
                            || str.charAt(k - 1) == '\n'
                            || Math.abs(caret(t, start).getY() - caret(t, k).getY()) > 3) {
                        String part = str.substring(start, k).stripTrailing();
                        var a = caret(t, start);
                        if (!part.isBlank())
                            nodes.add(
                                    new Object[] {
                                        "t",
                                        a.getX() - ox,
                                        a.getY() - oy,
                                        0.01,
                                        h,
                                        paint(t.getFill()),
                                        t.getFont().getSize(),
                                        t.getFont().getStyle(),
                                        part,
                                        t.getBaselineOffset(),
                                        t.getFont().getFamily(),
                                        sty
                                    });
                        start = k;
                    }
                }
            } else
                nodes.add(
                        new Object[] {
                            "t",
                            x,
                            y,
                            w,
                            h,
                            paint(t.getFill()),
                            t.getFont().getSize(),
                            t.getFont().getStyle(),
                            t.getText(),
                            t.getBaselineOffset(),
                            t.getFont().getFamily(),
                            sty
                        });
        }
        if (n instanceof ImageView iv && iv.getImage() != null && w > 0 && h > 0) {
            var im = iv.getImage();
            if (im.getWidth() > 0 && im.getHeight() > 0) {
                String file =
                        "asset"
                                + Integer.toHexString(java.util.Arrays.hashCode(pixels(im)))
                                + ".png";
                try {
                    ImageIO.write(
                            SwingFXUtils.fromFXImage(im, null), "png", out.resolve(file).toFile());
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
                nodes.add(new Object[] {"i", x, y, w, h, file});
            }
        }
        if (n instanceof Parent p) for (Node k : p.getChildrenUnmodifiable()) scan(k);
        if (clip != null) nodes.add(new Object[] {"end"});
        if (n.getOpacity() < 1) nodes.add(new Object[] {"end"});
    }

    static Point2D caret(Text t, int k) {
        var a = t.caretShape(k, true);
        if (a.length > 0 && a[0] instanceof MoveTo m) return t.localToScene(m.getX(), m.getY());
        return t.localToScene(0, 0);
    }

    static int[] pixels(javafx.scene.image.Image img) {
        return SwingFXUtils.fromFXImage(img, null)
                .getRGB(
                        0,
                        0,
                        (int) img.getWidth(),
                        (int) img.getHeight(),
                        null,
                        0,
                        (int) img.getWidth());
    }

    static String shape(Shape s) {
        if (s instanceof Line a)
            return "M"
                    + a.getStartX()
                    + " "
                    + a.getStartY()
                    + " L"
                    + a.getEndX()
                    + " "
                    + a.getEndY();
        if (s instanceof Rectangle a)
            return "M"
                    + a.getX()
                    + " "
                    + a.getY()
                    + "h"
                    + a.getWidth()
                    + "v"
                    + a.getHeight()
                    + "h-"
                    + a.getWidth()
                    + "Z";
        if (s instanceof Circle a) {
            double r = a.getRadius();
            return "M"
                    + (a.getCenterX() - r)
                    + " "
                    + a.getCenterY()
                    + "a"
                    + r
                    + " "
                    + r
                    + " 0 1 0 "
                    + 2 * r
                    + " 0a"
                    + r
                    + " "
                    + r
                    + " 0 1 0 "
                    + (-2 * r)
                    + " 0Z";
        }
        if (s instanceof Polygon a)
            return "M" + a.getPoints().toString().replaceAll("[^0-9., E-]", "") + "Z";
        if (s instanceof CubicCurve a)
            return "M"
                    + a.getStartX()
                    + " "
                    + a.getStartY()
                    + " C"
                    + a.getControlX1()
                    + " "
                    + a.getControlY1()
                    + " "
                    + a.getControlX2()
                    + " "
                    + a.getControlY2()
                    + " "
                    + a.getEndX()
                    + " "
                    + a.getEndY();
        if (s instanceof javafx.scene.shape.Path a) {
            StringBuilder b = new StringBuilder();
            for (PathElement e : a.getElements()) {
                if (e instanceof MoveTo z) b.append("M" + z.getX() + " " + z.getY());
                if (e instanceof LineTo z) b.append("L" + z.getX() + " " + z.getY());
                if (e instanceof CubicCurveTo z)
                    b.append(
                            "C"
                                    + z.getControlX1()
                                    + " "
                                    + z.getControlY1()
                                    + " "
                                    + z.getControlX2()
                                    + " "
                                    + z.getControlY2()
                                    + " "
                                    + z.getX()
                                    + " "
                                    + z.getY());
                if (e instanceof ClosePath) b.append("Z");
            }
            return b.toString();
        }
        return "";
    }

    static void shot(String key, Node node) throws Exception {
        Files.createDirectories(out);
        node.applyCss();
        if (node instanceof Parent p) p.layout();
        var snap = node.snapshot(null, null);
        System.out.println("CAPTURE " + key + " " + snap.getWidth() + " " + snap.getHeight());
        ImageIO.write(
                SwingFXUtils.fromFXImage(snap, null), "png", out.resolve(key + ".png").toFile());
        nodes = new ArrayList<>();
        var b = node.localToScene(node.getLayoutBounds());
        ox = b.getMinX();
        oy = b.getMinY();
        nodes.add(new Object[] {"size", b.getWidth(), b.getHeight()});
        scan(node);
        Files.writeString(out.resolve(key + ".json"), new Gson().toJson(nodes));
    }

    static Object invoke(Object o, String name, Object... args) throws Exception {
        Class<?> c = o instanceof Class<?> type ? type : o.getClass();
        for (Method m : c.getDeclaredMethods())
            if (m.getName().equals(name) && m.getParameterCount() == args.length) {
                m.setAccessible(true);
                return m.invoke(o, args);
            }
        throw new NoSuchMethodException(name);
    }

    static Object field(Class<?> c, String name) throws Exception {
        var f = c.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(null);
    }
}
