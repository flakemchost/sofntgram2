package com.sofnt.messenger.ui;

import android.content.Context;

import com.sofnt.messenger.theme.SofntFTheme;
import com.sofnt.messenger.theme.SofntGradientMath;
import com.sofnt.messenger.theme.SofntThemeEdit;

import org.telegram.messenger.R;

import java.util.Locale;

/**
 * FR-50: the gradient constructor. First the places where a gradient is drawn today (the chat wallpaper, linear or radial; outgoing messages,
 * linear: Telegram draws its bubbles itself), then the editor of one gradient: type, angle, radius and center, up to 4 stops with position and color,
 * and a live picture. Radial wallpapers are rendered into the wallpaper picture (SofntWallpaper); linear ones are drawn by Telegram from its own keys.
 */
public class SofntThemeGradientActivity extends SofntRowsActivity implements SofntGradientView.Listener {

    private final String target;
    private SofntGradientView gradientView;
    private SofntThemePreviewView preview;

    /** @param target null = the list of places */
    public SofntThemeGradientActivity(String target) {
        this.target = target;
    }

    @Override
    protected String screenTitle() {
        if (target == null) {
            return str(R.string.SofntThGradients);
        }
        return targetTitle(target);
    }

    private String targetTitle(String t) {
        return "chat_wallpaper".equals(t) ? str(R.string.SofntThTargetWallpaper) : str(R.string.SofntThTargetOutgoing);
    }

    @Override
    protected void build() {
        final SofntFTheme.Variant v = SofntThemeSession.variant();
        if (target == null) {
            buildTargets(v);
            return;
        }
        Context context = getParentActivity();
        final SofntFTheme.Gradient g = SofntThemeEdit.gradientOf(v, target);
        if (context != null) {
            if (preview == null) {
                preview = new SofntThemePreviewView(context);
            }
            preview.setVariant(v);
        }
        if (g == null) {
            view(preview);
            shadow();
            row(str(R.string.SofntThGradientCreate), targetTitle(target), () -> {
                SofntFTheme.Gradient n = SofntThemeEdit.newGradient(v, target, "linear");
                SofntThemeEdit.setGradient(v, n);
                if ("chat_wallpaper".equals(target)) {
                    SofntThemeEdit.wallpaperOptions(v).mode = SofntFTheme.WallpaperOptions.GRADIENT;
                }
                changed();
            });
            info(str(R.string.SofntThGradientNone));
            return;
        }
        if (context != null) {
            if (gradientView == null) {
                gradientView = new SofntGradientView(context);
                gradientView.setListener(this);
            }
            gradientView.setGradient(g);
        }
        view(preview);
        view(gradientView);
        shadow();

        header(str(R.string.SofntThGradientShape));
        if (SofntGradientMath.supportsRadial(target)) {
            row(str(R.string.SofntThGradientType), "radial".equals(g.type) ? str(R.string.SofntThRadial) : str(R.string.SofntThLinear), () ->
                    SofntThemeDialogs.list(this, str(R.string.SofntThGradientType), new CharSequence[]{str(R.string.SofntThLinear), str(R.string.SofntThRadial)}, which -> {
                        g.type = which == 1 ? "radial" : "linear";
                        changed();
                    }));
        } else {
            row(str(R.string.SofntThGradientType), str(R.string.SofntThLinear), null);
        }
        if ("radial".equals(g.type)) {
            slider(str(R.string.SofntThRadius), 5, 150, Math.round(g.radius * 100), "%", p -> {
                g.radius = p / 100f;
                live();
            });
            slider(str(R.string.SofntThCenterX), 0, 100, Math.round(g.centerX * 100), "%", p -> {
                g.centerX = p / 100f;
                live();
            });
            slider(str(R.string.SofntThCenterY), 0, 100, Math.round(g.centerY * 100), "%", p -> {
                g.centerY = p / 100f;
                live();
            });
        } else {
            slider(str(R.string.SofntThAngle), 0, 359, g.angle, "°", p -> {
                g.angle = p;
                live();
            });
            row(str(R.string.SofntThDirection), "", () ->
                    SofntThemeDialogs.list(this, str(R.string.SofntThDirection), new CharSequence[]{
                            str(R.string.SofntThDirRight), str(R.string.SofntThDirDown), str(R.string.SofntThDirLeft), str(R.string.SofntThDirUp), str(R.string.SofntThDirDiagonal)}, which -> {
                        g.angle = new int[]{0, 90, 180, 270, 135}[which];
                        changed();
                    }));
        }
        shadow();

        header(str(R.string.SofntThStops));
        for (int i = 0; i < g.stops.size(); i++) {
            final int index = i;
            SofntFTheme.Stop s = g.stops.get(i);
            colorRow(String.format(Locale.US, str(R.string.SofntThStopN), i + 1), SofntThemeDialogs.hex(s.color) + " · " + Math.round(s.pos * 100) + "%", s.color, false, () -> stopMenu(g, index));
        }
        if (g.stops.size() < SofntThemeEdit.MAX_EDITOR_STOPS) {
            row(str(R.string.SofntThAddStop), "", () -> {
                SofntThemeEdit.addStop(g);
                gradientView.setSelected(g.stops.size() - 1);
                changed();
            });
        }
        shadow();
        row(str(R.string.SofntThGradientRemove), "", () -> {
            SofntThemeEdit.removeGradient(v, target);
            if ("chat_wallpaper".equals(target) && v.wallpaperOptions != null && SofntFTheme.WallpaperOptions.GRADIENT.equals(v.wallpaperOptions.mode)) {
                v.wallpaperOptions.mode = SofntFTheme.WallpaperOptions.IMAGE;
                if (v.wallpaperOptions.isDefaultLook()) {
                    v.wallpaperOptions = null;
                }
            }
            changed();
        });
        info(SofntGradientMath.supportsRadial(target) ? str(R.string.SofntThGradientInfoWallpaper) : str(R.string.SofntThGradientInfoOutgoing));
    }

    private void buildTargets(SofntFTheme.Variant v) {
        header(v.name);
        String[] targets = {"chat_wallpaper", "chat_outBubble"};
        for (String t : targets) {
            final String tt = t;
            SofntFTheme.Gradient g = SofntThemeEdit.gradientOf(v, t);
            String value = g == null ? str(R.string.SofntThOff) : ("radial".equals(g.type) ? str(R.string.SofntThRadial) : str(R.string.SofntThLinear)) + " · " + g.stops.size();
            row(targetTitle(t), value, () -> presentFragment(new SofntThemeGradientActivity(tt)));
        }
        row(str(R.string.SofntThTargetOther), str(R.string.SofntThUnavailable), null);
        shadow();
        info(str(R.string.SofntThGradientsInfo));
    }

    private void stopMenu(SofntFTheme.Gradient g, int index) {
        final SofntFTheme.Stop s = g.stops.get(index);
        gradientView.setSelected(index);
        CharSequence[] items = {str(R.string.SofntThStopColor), str(R.string.SofntThStopPosition), str(R.string.SofntThStopRemove)};
        SofntThemeDialogs.list(this, String.format(Locale.US, str(R.string.SofntThStopN), index + 1), items, which -> {
            if (which == 0) {
                SofntThemeDialogs.pickColor(this, str(R.string.SofntThStopColor), s.color, argb -> {
                    s.color = argb;
                    changed();
                });
            } else if (which == 1) {
                SofntThemeDialogs.askText(this, str(R.string.SofntThStopPosition) + " 0..100", String.valueOf(Math.round(s.pos * 100)), text -> {
                    try {
                        s.pos = Math.max(0, Math.min(100, Integer.parseInt(text.trim()))) / 100f;
                        changed();
                    } catch (NumberFormatException ignore) {
                    }
                });
            } else if (!SofntThemeEdit.removeStop(g, index)) {
                SofntThemeDialogs.confirm(this, str(R.string.SofntThStopRemove), str(R.string.SofntThTwoStops), str(R.string.OK), () -> {
                });
            } else {
                changed();
            }
        });
    }

    /** The model changed in a way the rows must show (a type, a stop): save to the session and build again. */
    private void changed() {
        SofntFTheme.Gradient g = SofntThemeEdit.gradientOf(SofntThemeSession.variant(), target);
        if (g != null) {
            SofntGradientMath.normalize(g, SofntThemeEdit.MAX_EDITOR_STOPS);
        }
        SofntThemeSession.markDirty();
        refresh();
    }

    /** A slider moved: only the pictures are redrawn. */
    private void live() {
        SofntThemeSession.markDirty();
        if (preview != null) {
            preview.setVariant(SofntThemeSession.variant());
        }
        if (gradientView != null) {
            gradientView.invalidate();
        }
    }

    @Override
    public void onGradientChanged() {
        SofntThemeSession.markDirty();
        if (preview != null) {
            preview.setVariant(SofntThemeSession.variant());
        }
    }

    @Override
    public void onStopSelected(int index) {
        refresh();
    }
}
