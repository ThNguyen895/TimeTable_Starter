package com.example.mytimetable;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/**
 * Lightweight Canvas-drawn geometric icons and hero banner artwork (zero external assets/deps).
 */
final class UiIcons {

    private UiIcons() {
    }

    static Drawable appLogo(int primaryColor, float density) {
        return new BaseIcon(density) {
            @Override
            public void draw(Canvas c) {
                Rect b = getBounds();
                float w = b.width();
                float h = b.height();
                Paint p = fillPaint(primaryColor);
                c.drawRoundRect(new RectF(0, 0, w, h), w * 0.28f, h * 0.28f, p);

                // White calendar grid inside
                Paint white = fillPaint(Color.WHITE);
                float pad = w * 0.24f;
                float top = h * 0.28f;
                float innerW = w - pad * 2f;
                float innerH = h - pad - top;
                c.drawRoundRect(new RectF(pad, top, pad + innerW, top + innerH), w * 0.10f, w * 0.10f, white);

                // Top pins
                float pinW = w * 0.08f;
                float pinH = h * 0.12f;
                c.drawRoundRect(new RectF(w * 0.32f, h * 0.20f, w * 0.32f + pinW, h * 0.20f + pinH), pinW / 2f, pinW / 2f, white);
                c.drawRoundRect(new RectF(w * 0.60f, h * 0.20f, w * 0.60f + pinW, h * 0.20f + pinH), pinW / 2f, pinW / 2f, white);

                // Accent mini grid dots
                Paint dot = fillPaint(primaryColor);
                float cellW = innerW / 3.6f;
                float cellH = innerH / 3.6f;
                for (int r = 0; r < 2; r++) {
                    for (int col = 0; col < 3; col++) {
                        float cx = pad + innerW * 0.16f + col * (cellW * 1.05f);
                        float cy = top + innerH * 0.28f + r * (cellH * 1.2f);
                        c.drawRoundRect(new RectF(cx, cy, cx + cellW * 0.72f, cy + cellH * 0.72f),
                                w * 0.03f, w * 0.03f, dot);
                    }
                }
            }
        };
    }

    static Drawable dashboard(int color, float density) {
        return new BaseIcon(density) {
            @Override
            public void draw(Canvas c) {
                Rect b = getBounds();
                float w = b.width();
                float h = b.height();
                Paint p = strokePaint(color, Math.max(1.5f * density, w * 0.085f));
                float pad = w * 0.14f;
                float gap = w * 0.12f;
                float box = (w - pad * 2f - gap) / 2f;
                float r = box * 0.22f;
                c.drawRoundRect(new RectF(pad, pad, pad + box, pad + box), r, r, p);
                c.drawRoundRect(new RectF(pad + box + gap, pad, pad + box * 2f + gap, pad + box), r, r, p);
                c.drawRoundRect(new RectF(pad, pad + box + gap, pad + box, pad + box * 2f + gap), r, r, p);
                c.drawRoundRect(new RectF(pad + box + gap, pad + box + gap, pad + box * 2f + gap, pad + box * 2f + gap), r, r, p);
            }
        };
    }

    static Drawable calendar(int color, float density) {
        return new BaseIcon(density) {
            @Override
            public void draw(Canvas c) {
                Rect b = getBounds();
                float w = b.width();
                float h = b.height();
                float sw = Math.max(1.5f * density, w * 0.085f);
                Paint p = strokePaint(color, sw);
                float pad = w * 0.14f;
                float top = h * 0.22f;
                c.drawRoundRect(new RectF(pad, top, w - pad, h - pad), w * 0.14f, w * 0.14f, p);
                c.drawLine(pad, h * 0.42f, w - pad, h * 0.42f, p);
                c.drawLine(w * 0.34f, h * 0.12f, w * 0.34f, h * 0.28f, p);
                c.drawLine(w * 0.66f, h * 0.12f, w * 0.66f, h * 0.28f, p);

                Paint dot = fillPaint(color);
                float r = w * 0.045f;
                c.drawCircle(w * 0.34f, h * 0.58f, r, dot);
                c.drawCircle(w * 0.50f, h * 0.58f, r, dot);
                c.drawCircle(w * 0.66f, h * 0.58f, r, dot);
                c.drawCircle(w * 0.34f, h * 0.72f, r, dot);
                c.drawCircle(w * 0.50f, h * 0.72f, r, dot);
            }
        };
    }

    static Drawable bell(int color, float density) {
        return new BaseIcon(density) {
            @Override
            public void draw(Canvas c) {
                Rect b = getBounds();
                float w = b.width();
                float h = b.height();
                float sw = Math.max(1.5f * density, w * 0.085f);
                Paint p = strokePaint(color, sw);

                Path path = new Path();
                path.moveTo(w * 0.22f, h * 0.70f);
                path.lineTo(w * 0.78f, h * 0.70f);
                path.quadTo(w * 0.72f, h * 0.62f, w * 0.72f, h * 0.44f);
                path.cubicTo(w * 0.72f, h * 0.25f, w * 0.62f, h * 0.18f, w * 0.50f, h * 0.18f);
                path.cubicTo(w * 0.38f, h * 0.18f, w * 0.28f, h * 0.25f, w * 0.28f, h * 0.44f);
                path.quadTo(w * 0.28f, h * 0.62f, w * 0.22f, h * 0.70f);
                path.close();
                c.drawPath(path, p);

                // Top knob
                c.drawLine(w * 0.50f, h * 0.11f, w * 0.50f, h * 0.18f, p);
                // Bottom clapper arc
                RectF arc = new RectF(w * 0.40f, h * 0.68f, w * 0.60f, h * 0.86f);
                c.drawArc(arc, 0, 180, false, p);
            }
        };
    }

    static Drawable warning(int color, float density) {
        return new BaseIcon(density) {
            @Override
            public void draw(Canvas c) {
                Rect b = getBounds();
                float w = b.width();
                float h = b.height();
                float sw = Math.max(1.5f * density, w * 0.085f);
                Paint p = strokePaint(color, sw);
                p.setStrokeJoin(Paint.Join.ROUND);

                Path tri = new Path();
                tri.moveTo(w * 0.50f, h * 0.16f);
                tri.lineTo(w * 0.86f, h * 0.80f);
                tri.lineTo(w * 0.14f, h * 0.80f);
                tri.close();
                c.drawPath(tri, p);

                c.drawLine(w * 0.50f, h * 0.40f, w * 0.50f, h * 0.58f, p);
                Paint dot = fillPaint(color);
                c.drawCircle(w * 0.50f, h * 0.70f, sw * 0.55f, dot);
            }
        };
    }

    static Drawable device(int color, float density) {
        return new BaseIcon(density) {
            @Override
            public void draw(Canvas c) {
                Rect b = getBounds();
                float w = b.width();
                float h = b.height();
                float sw = Math.max(1.5f * density, w * 0.085f);
                Paint p = strokePaint(color, sw);
                c.drawRoundRect(new RectF(w * 0.24f, h * 0.12f, w * 0.76f, h * 0.88f),
                        w * 0.12f, w * 0.12f, p);
                c.drawLine(w * 0.42f, h * 0.78f, w * 0.58f, h * 0.78f, p);
            }
        };
    }

    static Drawable sun(int color, float density) {
        return new BaseIcon(density) {
            @Override
            public void draw(Canvas c) {
                Rect b = getBounds();
                float w = b.width();
                float h = b.height();
                float cx = w * 0.5f;
                float cy = h * 0.5f;
                float sw = Math.max(1.5f * density, w * 0.085f);
                Paint p = strokePaint(color, sw);
                c.drawCircle(cx, cy, w * 0.20f, p);
                float rIn = w * 0.31f;
                float rOut = w * 0.41f;
                for (int i = 0; i < 8; i++) {
                    double angle = Math.toRadians(i * 45.0);
                    float cos = (float) Math.cos(angle);
                    float sin = (float) Math.sin(angle);
                    c.drawLine(cx + cos * rIn, cy + sin * rIn,
                            cx + cos * rOut, cy + sin * rOut, p);
                }
            }
        };
    }

    static Drawable moon(int color, float density) {
        return new BaseIcon(density) {
            @Override
            public void draw(Canvas c) {
                Rect b = getBounds();
                float w = b.width();
                float h = b.height();
                float sw = Math.max(1.5f * density, w * 0.085f);
                Paint p = strokePaint(color, sw);
                Path path = new Path();
                // Clean crescent moon
                RectF outer = new RectF(w * 0.18f, h * 0.16f, w * 0.82f, h * 0.84f);
                path.addArc(outer, 45f, 240f);
                path.quadTo(w * 0.44f, h * 0.50f,
                        w * 0.50f + (float) (w * 0.32f * Math.cos(Math.toRadians(45))),
                        h * 0.50f + (float) (h * 0.34f * Math.sin(Math.toRadians(45))));
                c.drawPath(path, p);
            }
        };
    }

    static Drawable check(int color, float density) {
        return new BaseIcon(density) {
            @Override
            public void draw(Canvas c) {
                Rect b = getBounds();
                float w = b.width();
                float h = b.height();
                float sw = Math.max(1.8f * density, w * 0.12f);
                Paint p = strokePaint(color, sw);
                Path path = new Path();
                path.moveTo(w * 0.22f, h * 0.52f);
                path.lineTo(w * 0.42f, h * 0.72f);
                path.lineTo(w * 0.78f, h * 0.30f);
                c.drawPath(path, p);
            }
        };
    }

    static Drawable csvFile(int color, float density) {
        return new BaseIcon(density) {
            @Override
            public void draw(Canvas c) {
                Rect b = getBounds();
                float w = b.width();
                float h = b.height();
                float sw = Math.max(1.5f * density, w * 0.085f);
                Paint p = strokePaint(color, sw);

                // Document outline with folded top-right corner
                Path doc = new Path();
                doc.moveTo(w * 0.22f, h * 0.14f);
                doc.lineTo(w * 0.58f, h * 0.14f);
                doc.lineTo(w * 0.78f, h * 0.34f);
                doc.lineTo(w * 0.78f, h * 0.86f);
                doc.lineTo(w * 0.22f, h * 0.86f);
                doc.close();
                c.drawPath(doc, p);

                // Fold lines
                c.drawLine(w * 0.58f, h * 0.14f, w * 0.58f, h * 0.34f, p);
                c.drawLine(w * 0.58f, h * 0.34f, w * 0.78f, h * 0.34f, p);

                // Table rows inside document
                c.drawLine(w * 0.33f, h * 0.50f, w * 0.67f, h * 0.50f, p);
                c.drawLine(w * 0.33f, h * 0.63f, w * 0.67f, h * 0.63f, p);
                c.drawLine(w * 0.33f, h * 0.75f, w * 0.56f, h * 0.75f, p);
            }
        };
    }

    static Drawable stats(int color, float density) {
        return new BaseIcon(density) {
            @Override
            public void draw(Canvas c) {
                Rect b = getBounds();
                float w = b.width();
                float h = b.height();
                float sw = Math.max(1.6f * density, w * 0.085f);
                Paint p = strokePaint(color, sw);
                float r = w * 0.06f;

                // 3 clean vertical bars (short, tall, medium)
                c.drawRoundRect(new RectF(w * 0.16f, h * 0.54f, w * 0.33f, h * 0.84f), r, r, p);
                c.drawRoundRect(new RectF(w * 0.42f, h * 0.18f, w * 0.59f, h * 0.84f), r, r, p);
                c.drawRoundRect(new RectF(w * 0.68f, h * 0.38f, w * 0.85f, h * 0.84f), r, r, p);
            }
        };
    }

    static Drawable tag(int color, float density) {
        return new BaseIcon(density) {
            @Override
            public void draw(Canvas c) {
                Rect b = getBounds();
                float w = b.width();
                float h = b.height();
                float sw = Math.max(1.5f * density, w * 0.085f);
                Paint p = strokePaint(color, sw);

                Path path = new Path();
                path.moveTo(w * 0.18f, h * 0.18f);
                path.lineTo(w * 0.52f, h * 0.18f);
                path.lineTo(w * 0.84f, h * 0.50f);
                path.lineTo(w * 0.50f, h * 0.84f);
                path.lineTo(w * 0.18f, h * 0.52f);
                path.close();
                c.drawPath(path, p);

                Paint dot = fillPaint(color);
                c.drawCircle(w * 0.34f, h * 0.34f, w * 0.06f, dot);
            }
        };
    }

    static Drawable search(int color, float density) {
        return new BaseIcon(density) {
            @Override
            public void draw(Canvas c) {
                Rect b = getBounds();
                float w = b.width();
                float h = b.height();
                float sw = Math.max(1.6f * density, w * 0.09f);
                Paint p = strokePaint(color, sw);
                float cx = w * 0.44f;
                float cy = h * 0.44f;
                float r = w * 0.27f;
                c.drawCircle(cx, cy, r, p);
                float start = (float) (r * 0.72);
                c.drawLine(cx + start, cy + start, w * 0.84f, h * 0.84f, p);
            }
        };
    }

    static Drawable scan(int color, float density) {
        return new BaseIcon(density) {
            @Override
            public void draw(Canvas c) {
                Rect b = getBounds();
                float w = b.width();
                float h = b.height();
                float sw = Math.max(1.8f * density, w * 0.095f);
                Paint p = strokePaint(color, sw);
                float m = w * 0.16f;
                float arm = w * 0.22f;
                float r = w * 0.08f;

                // Top-left corner
                Path tl = new Path();
                tl.moveTo(m, m + arm);
                tl.lineTo(m, m + r);
                tl.quadTo(m, m, m + r, m);
                tl.lineTo(m + arm, m);
                c.drawPath(tl, p);

                // Top-right corner
                Path tr = new Path();
                tr.moveTo(w - m - arm, m);
                tr.lineTo(w - m - r, m);
                tr.quadTo(w - m, m, w - m, m + r);
                tr.lineTo(w - m, m + arm);
                c.drawPath(tr, p);

                // Bottom-left corner
                Path bl = new Path();
                bl.moveTo(m, h - m - arm);
                bl.lineTo(m, h - m - r);
                bl.quadTo(m, h - m, m + r, h - m);
                bl.lineTo(m + arm, h - m);
                c.drawPath(bl, p);

                // Bottom-right corner
                Path br = new Path();
                br.moveTo(w - m - arm, h - m);
                br.lineTo(w - m - r, h - m);
                br.quadTo(w - m, h - m, w - m, h - m - r);
                br.lineTo(w - m, h - m - arm);
                c.drawPath(br, p);

                // Horizontal scan line across center
                c.drawLine(m + w * 0.06f, h * 0.50f, w - m - w * 0.06f, h * 0.50f, p);
            }
        };
    }

    /**
     * Gradient hero banner background with soft concentric circles
     * and the tilted translucent calendar + floating bell badge on the right.
     */
    static Drawable heroBannerBackground(int heroStart, int heroEnd, int badgeIconColor, float density) {
        return new BaseIcon(density) {
            @Override
            public void draw(Canvas c) {
                Rect b = getBounds();
                float w = b.width();
                float h = b.height();
                if (w <= 0 || h <= 0) return;

                float radius = 20f * density;
                Path clip = new Path();
                clip.addRoundRect(new RectF(0, 0, w, h), radius, radius, Path.Direction.CW);
                c.save();
                c.clipPath(clip);

                // Dynamic accent gradient
                Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
                bg.setShader(new LinearGradient(
                        0, 0, w, h * 0.4f,
                        heroStart,
                        heroEnd,
                        Shader.TileMode.CLAMP
                ));
                c.drawRect(0, 0, w, h, bg);

                // Decorative translucent circles on the right
                float cx = w - 54f * density;
                float cy = h * 0.50f;
                Paint c1 = fillPaint(Color.parseColor("#18FFFFFF"));
                c.drawCircle(cx, cy, 78f * density, c1);
                Paint c2 = fillPaint(Color.parseColor("#14FFFFFF"));
                c.drawCircle(cx, cy, 50f * density, c2);

                // Tilted translucent calendar card (balanced for taller hero card)
                c.save();
                c.translate(cx - 7f * density, cy - 1f * density);
                c.rotate(-10f);
                float cardW = 62f * density;
                float cardH = 52f * density;
                RectF cardRect = new RectF(-cardW / 2f, -cardH / 2f, cardW / 2f, cardH / 2f);
                Paint cardFill = fillPaint(Color.parseColor("#2CFFFFFF"));
                c.drawRoundRect(cardRect, 11f * density, 11f * density, cardFill);
                Paint cardStroke = strokePaint(Color.parseColor("#44FFFFFF"), 1f * density);
                c.drawRoundRect(cardRect, 11f * density, 11f * density, cardStroke);

                // Mini grid cells inside tilted calendar
                Paint cellSoft = fillPaint(Color.parseColor("#40FFFFFF"));
                Paint cellBright = fillPaint(Color.parseColor("#E6FFFFFF"));
                float cellW = 12.5f * density;
                float cellH = 6.5f * density;
                float startX = -cardW / 2f + 8f * density;
                float startY = -cardH / 2f + 19f * density;
                for (int r = 0; r < 2; r++) {
                    for (int col = 0; col < 3; col++) {
                        float x = startX + col * (cellW + 4f * density);
                        float y = startY + r * (cellH + 4.5f * density);
                        Paint cellPaint = (r == 0 && col == 1) ? cellBright : cellSoft;
                        c.drawRoundRect(new RectF(x, y, x + cellW, y + cellH),
                                3f * density, 3f * density, cellPaint);
                    }
                }
                c.restore();

                // Floating white rounded-square bell badge
                c.save();
                float badgeSize = 27f * density;
                float bx = cx + 17f * density;
                float by = cy + 14f * density;
                c.translate(bx, by);
                c.rotate(10f);
                RectF badgeRect = new RectF(-badgeSize / 2f, -badgeSize / 2f, badgeSize / 2f, badgeSize / 2f);
                Paint badgeFill = fillPaint(Color.parseColor("#F0F6FF"));
                c.drawRoundRect(badgeRect, 8.5f * density, 8.5f * density, badgeFill);

                // Bell inside badge (properly centered)
                Drawable bell = bell(badgeIconColor, density);
                int half = Math.round(8.5f * density);
                c.translate(-half, -half);
                bell.setBounds(0, 0, half * 2, half * 2);
                bell.draw(c);
                c.restore();

                c.restore();
            }
        };
    }

    private static Paint fillPaint(int color) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
        return p;
    }

    private static Paint strokePaint(int color, float strokeWidth) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(strokeWidth);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setColor(color);
        return p;
    }

    private abstract static class BaseIcon extends Drawable {
        final float density;

        BaseIcon(float density) {
            this.density = density;
        }

        @Override
        public void setAlpha(int alpha) {
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }
}
