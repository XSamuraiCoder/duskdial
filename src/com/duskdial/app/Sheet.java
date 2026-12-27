package com.duskdial.app;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.time.LocalDate;
import java.time.format.TextStyle;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/** The app's own prompt: a panel that slides up from the bottom. Stands in for every system dialog. */
final class Sheet {
    final LinearLayout panel;
    private final Context c;
    private final LinearLayout buttons;
    private Dialog dialog;

    Sheet(Context context, String title) {
        c = context;
        panel = new LinearLayout(c);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setClickable(true); // taps inside must not close it
        int pad = dp(20);
        panel.setPadding(pad, dp(10), pad, dp(16));
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(0xFF1A1A1C);
        float r = dp(28);
        shape.setCornerRadii(new float[] {r, r, r, r, 0, 0, 0, 0});
        panel.setBackground(shape);

        View handle = new View(c);
        handle.setBackground(Ui.box(0x44FFFFFF, dp(3)));
        LinearLayout.LayoutParams grip = new LinearLayout.LayoutParams(dp(40), dp(5));
        grip.gravity = Gravity.CENTER_HORIZONTAL;
        grip.bottomMargin = dp(14);
        panel.addView(handle, grip);

        TextView heading = Ui.text(c, title, 20, Ui.TEXT);
        heading.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        panel.addView(heading);
        buttons = new LinearLayout(c);
    }

    Sheet message(String words) {
        TextView t = Ui.text(c, words, 15, Ui.DIM);
        t.setPadding(0, dp(8), 0, dp(4));
        panel.addView(t);
        return this;
    }

    /** Content that scrolls when it is taller than about half the screen. */
    Sheet add(View content) {
        ScrollView scroll = new ScrollView(c) {
            @Override protected void onMeasure(int w, int h) {
                int most = (int) (getResources().getDisplayMetrics().heightPixels * 0.55f);
                // Less when the keyboard or a low screen leaves less, so the buttons stay in view.
                if (MeasureSpec.getMode(h) != MeasureSpec.UNSPECIFIED) {
                    most = Math.min(most, MeasureSpec.getSize(h));
                }
                super.onMeasure(w, MeasureSpec.makeMeasureSpec(most, MeasureSpec.AT_MOST));
            }
        };
        scroll.addView(content);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2, 1);
        p.topMargin = dp(12);
        panel.addView(scroll, p);
        return this;
    }

    Sheet button(String name, boolean primary, Runnable then) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, primary ? 1.3f : 1);
        p.leftMargin = buttons.getChildCount() == 0 ? 0 : dp(8);
        TextView b = Ui.button(c, name, primary, v -> {
            close();
            if (then != null) then.run();
        });
        buttons.addView(b, p);
        if (buttons.getParent() == null) {
            LinearLayout.LayoutParams row = new LinearLayout.LayoutParams(-1, -2);
            row.topMargin = dp(16);
            panel.addView(buttons, row);
        }
        return this;
    }

    boolean showingOn(Context context) {
        return c == context && dialog != null && dialog.isShowing();
    }

    void close() {
        if (dialog != null) dialog.dismiss();
    }

    void show() {
        dialog = new Dialog(c, android.R.style.Theme_Translucent_NoTitleBar);
        FrameLayout scrim = new FrameLayout(c) {
            @Override protected void onMeasure(int w, int h) {
                panel.getLayoutParams().width = Math.min(MeasureSpec.getSize(w), dp(560));
                super.onMeasure(w, h);
            }
        };
        scrim.setBackgroundColor(0x99000000);
        scrim.setFitsSystemWindows(true); // stays above the navigation bar and the keyboard
        scrim.setOnClickListener(v -> close());
        scrim.addView(panel, new FrameLayout.LayoutParams(-1, -2,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL));
        dialog.setContentView(scrim);
        Window window = dialog.getWindow();
        window.setBackgroundDrawable(new ColorDrawable(0));
        window.setLayout(-1, -1);
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        // Keep the clock's full screen while a sheet is over it.
        Activity activity = activity(c);
        if (activity != null) {
            window.getDecorView().setSystemUiVisibility(
                    activity.getWindow().getDecorView().getSystemUiVisibility());
        }
        panel.setTranslationY(dp(260));
        panel.animate().translationY(0).setDuration(240).setInterpolator(new DecelerateInterpolator());
        dialog.show();
    }

    private static Activity activity(Context c) {
        while (c instanceof ContextWrapper) {
            if (c instanceof Activity) return (Activity) c;
            c = ((ContextWrapper) c).getBaseContext();
        }
        return null;
    }

    private int dp(float v) {
        return Ui.dp(c, v);
    }

    // ---- Ready-made prompts ----

    /** Name and date for the countdown. */
    static void event(Context c, SharedPreferences prefs, Runnable done) {
        EditText input = Sheet.field(c, "Name, e.g. Holiday", prefs.getString("eventName", ""));
        input.setSingleLine();
        Sheet sheet = new Sheet(c, "Countdown to").add(input).button("Cancel", false, null);
        if (prefs.contains("eventName")) {
            sheet.button("Remove", false, () -> {
                prefs.edit().remove("eventName").remove("eventDay").apply();
                done.run();
            });
        }
        sheet.button("Pick date", true, () -> {
            String name = input.getText().toString().trim();
            LocalDate start = prefs.contains("eventDay")
                    ? LocalDate.ofEpochDay(prefs.getLong("eventDay", 0)) : LocalDate.now();
            Sheet.date(c, start, day -> {
                prefs.edit().putString("eventName", name.isEmpty() ? "the day" : name)
                        .putLong("eventDay", day.toEpochDay()).apply();
                done.run();
            });
        }).show();
    }

    /** A list to pick one from; `checked` is marked, or nothing if negative. */
    static void list(Context c, String title, String[] names, int checked, IntConsumer pick) {
        listSheet(c, title, names, checked, pick).show();
    }

    static Sheet listSheet(Context c, String title, String[] names, int checked, IntConsumer pick) {
        Sheet sheet = new Sheet(c, title);
        LinearLayout rows = new LinearLayout(c);
        rows.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < names.length; i++) {
            final int index = i;
            boolean on = i == checked;
            TextView row = Ui.text(c, names[i], 16, on ? Ui.ACCENT : Ui.TEXT);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinHeight(sheet.dp(52));
            row.setPadding(sheet.dp(18), 0, sheet.dp(18), 0);
            Ui.press(row, on ? (Ui.ACCENT & 0x00FFFFFF) | 0x33000000 : 0xFF252528, sheet.dp(16));
            row.setSelected(on);
            row.setOnClickListener(v -> {
                sheet.close();
                pick.accept(index);
            });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
            p.bottomMargin = sheet.dp(6);
            rows.addView(row, p);
        }
        return sheet.add(rows);
    }

    static void ask(Context c, String title, String message, String yes, Runnable then) {
        new Sheet(c, title).message(message).button("Not now", false, null).button(yes, true, then).show();
    }

    static void tell(Context c, String title, String message) {
        new Sheet(c, title).message(message).button("OK", true, null).show();
    }

    static EditText field(Context c, String hint, String initial) {
        EditText input = new EditText(c);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setHint(hint);
        input.setText(initial);
        input.setSelection(input.length());
        input.setTextColor(Ui.TEXT);
        input.setHintTextColor(Ui.DIM);
        input.setHighlightColor((Ui.ACCENT & 0x00FFFFFF) | 0x55000000);
        input.setTextSize(17);
        input.setBackground(Ui.box(0xFF252528, Ui.dp(c, 16)));
        input.setPadding(Ui.dp(c, 18), Ui.dp(c, 14), Ui.dp(c, 18), Ui.dp(c, 14));
        return input;
    }

    static void input(Context c, String title, String hint, String initial, Consumer<String> save) {
        EditText field = field(c, hint, initial);
        new Sheet(c, title).add(field).button("Cancel", false, null)
                .button("Save", true, () -> save.accept(field.getText().toString())).show();
    }

    static void date(Context c, LocalDate start, Consumer<LocalDate> save) {
        dateSheet(c, start, save).show();
    }

    static Sheet dateSheet(Context c, LocalDate start, Consumer<LocalDate> save) {
        Sheet sheet = new Sheet(c, "Pick a date");
        LinearLayout calendar = new LinearLayout(c);
        calendar.setOrientation(LinearLayout.VERTICAL);
        final LocalDate[] chosen = {start};
        month(sheet, calendar, start.withDayOfMonth(1), chosen);
        return sheet.add(calendar).button("Cancel", false, null)
                .button("Save", true, () -> save.accept(chosen[0]));
    }

    /** Fills the calendar with one month; redrawn on every pick or page. */
    private static void month(Sheet sheet, LinearLayout into, LocalDate first, LocalDate[] chosen) {
        Context c = sheet.c;
        into.removeAllViews();
        LinearLayout head = new LinearLayout(c);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = Ui.text(c, first.getMonth().getDisplayName(TextStyle.FULL, Locale.getDefault())
                + " " + first.getYear(), 17, Ui.TEXT);
        title.setGravity(Gravity.CENTER);
        head.addView(Ui.button(c, "\u2039", false,
                v -> month(sheet, into, first.minusMonths(1), chosen)));
        head.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        head.addView(Ui.button(c, "\u203A", false,
                v -> month(sheet, into, first.plusMonths(1), chosen)));
        into.addView(head);

        int blanks = first.getDayOfWeek().getValue() - 1; // weeks start on Monday
        String[] week = {"M", "T", "W", "T", "F", "S", "S"};
        for (int row = -1; row < 6; row++) {
            LinearLayout line = new LinearLayout(c);
            for (int column = 0; column < 7; column++) {
                int day = row * 7 + column - blanks + 1;
                boolean real = row >= 0 && day >= 1 && day <= first.lengthOfMonth();
                LocalDate date = real ? first.withDayOfMonth(day) : null;
                boolean on = real && date.equals(chosen[0]);
                TextView cell = Ui.text(c, row < 0 ? week[column] : real ? String.valueOf(day) : "",
                        row < 0 ? 12 : 15, on ? 0xFF121214 : row < 0 ? Ui.DIM : Ui.TEXT);
                cell.setGravity(Gravity.CENTER);
                if (real) {
                    Ui.press(cell, on ? Ui.ACCENT : 0x00000000, sheet.dp(20));
                    cell.setOnClickListener(v -> {
                        chosen[0] = date;
                        month(sheet, into, first, chosen);
                    });
                }
                line.addView(cell, new LinearLayout.LayoutParams(0, sheet.dp(row < 0 ? 28 : 40), 1));
            }
            into.addView(line);
        }
    }
}
