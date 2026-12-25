package sk.sochan.control705.ui.panels;

import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.text.InputType;
import android.text.TextUtils;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Arrays;
import java.util.Locale;

import sk.sochan.control705.R;
import sk.sochan.control705.radio.Ctcss;
import sk.sochan.control705.radio.Function;
import sk.sochan.control705.radio.MemoryChannel;
import sk.sochan.control705.radio.Mode;
import sk.sochan.control705.rig.Rig;
import sk.sochan.control705.rig.RigState;
import sk.sochan.control705.ui.Controls;
import sk.sochan.control705.ui.Ui;

/**
 * The radio's memory and call channels: VFO / memory / call mode, the
 * channels of a group (read on demand, 100 reads take a few seconds),
 * storing what is tuned now and clearing a channel.
 */
public final class MemoryPanel extends Panel {

    private static final int GROUPS = 100;
    private static final int CHANNELS = 100;

    private final Controls.Keys modes;
    private final Button groupButton;
    private final TextView status;
    private final LinearLayout list;
    /** The channels of the shown group as read; null = empty or not read yet. */
    private final MemoryChannel[] channels = new MemoryChannel[CHANNELS];
    private final boolean[] read = new boolean[CHANNELS];
    private int group;
    /** A channel just stored or cleared: its read-back says how it went. */
    private int changing = -1;
    private boolean loaded;
    private RigState last;

    public MemoryPanel(Context context, final Host host) {
        super(context, host);
        LinearLayout modeCard = Controls.card(view, "Channel mode");
        modes = Controls.keys(modeCard, 3, new String[]{"VFO", "MEMORY", "CALL"}, new Controls.OnChip() {
            @Override
            public void onChip(int i) {
                Rig r = host.rig();
                if (r == null) {
                    return;
                }
                if (i == 0) {
                    r.selectVfoMode();
                } else if (i == 1) {
                    RigState s = r.snapshot();
                    r.selectMemory(group, s.channelMode == RigState.MEMORY_MODE ? s.memoryChannel : firstStored());
                } else {
                    r.selectMemory(MemoryChannel.CALL_GROUP, 0);
                }
            }
        });
        Controls.hint(modeCard, "The radio can't be asked which mode it is in: this shows what was chosen here.");

        LinearLayout channelCard = Controls.card(view, "Memory channels");
        LinearLayout row = Controls.row(channelCard);
        groupButton = Controls.button(row, "", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                chooseGroup();
            }
        });
        Controls.button(row, "Read", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                load();
            }
        });
        showGroup();
        status = Controls.hint(channelCard, "Read the group to see its channels.");
        list = new LinearLayout(context);
        list.setOrientation(LinearLayout.VERTICAL);
        channelCard.addView(list);
        Controls.button(channelCard, "Store what is tuned now…", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                store();
            }
        });
        Controls.hint(channelCard, "Tap a channel to tune to it, hold it to clear it.");
    }

    private void showGroup() {
        groupButton.setText(String.format(Locale.US, "Group %02d", group));
    }

    private void chooseGroup() {
        String[] names = new String[GROUPS];
        for (int i = 0; i < GROUPS; i++) {
            names[i] = String.format(Locale.US, "Group %02d", i);
        }
        new AlertDialog.Builder(context)
                .setTitle("Memory group")
                .setSingleChoiceItems(names, group, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int i) {
                        group = i;
                        showGroup();
                        d.dismiss();
                        load();
                    }
                })
                .show();
    }

    private void load() {
        Rig r = host.rig();
        if (r == null) {
            status.setText("Connect to the radio first.");
            return;
        }
        loaded = true;
        Arrays.fill(channels, null);
        Arrays.fill(read, false);
        showList();
        status.setText("Reading group " + String.format(Locale.US, "%02d", group) + "…");
        final int wanted = group;
        r.readMemories(wanted, new Rig.MemoryCallback() {
            @Override
            public void onMemory(final int g, final int number, final MemoryChannel channel) {
                view.post(new Runnable() {
                    @Override
                    public void run() {
                        if (g == group && number < CHANNELS) {
                            channels[number] = channel;
                            read[number] = true;
                            showList();
                            if (number == changing) {
                                changing = -1;
                                status.setText(String.format(Locale.US, "Channel %02d %s.", number,
                                        channel != null ? "stored" : "is empty now"));
                            }
                        }
                    }
                });
            }
        });
    }

    private void showList() {
        list.removeAllViews();
        int done = 0;
        int stored = 0;
        for (int i = 0; i < CHANNELS; i++) {
            done += read[i] ? 1 : 0;
            if (channels[i] != null) {
                stored++;
                list.addView(rowFor(channels[i]));
            }
        }
        if (done == CHANNELS) {
            status.setText(stored == 0 ? "No channels stored in this group." : stored + " channels stored.");
        } else if (done > 0) {
            status.setText("Reading… " + done + " of " + CHANNELS);
        }
        highlight();
    }

    private TextView rowFor(final MemoryChannel m) {
        TextView t = new TextView(context);
        t.setTextAppearance(R.style.Readout);
        t.setTextSize(15);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        int pad = Ui.dpi(context, 10);
        t.setPadding(0, pad, 0, pad);
        t.setTag(m);
        t.setText(describe(m));
        t.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Rig r = host.rig();
                if (r != null) {
                    r.selectMemory(m.group, m.channel);
                }
            }
        });
        t.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                confirmClear(m);
                return true;
            }
        });
        return t;
    }

    /** "07  145.600.000  FM  DUP− T 77.0 Hz  OM0OUB" */
    static String describe(MemoryChannel m) {
        StringBuilder sb = new StringBuilder();
        sb.append(m.number()).append("  ").append(Ui.formatFreq(m.hz)).append("  ").append(Mode.name(m.mode));
        if (m.duplex == 1) {
            sb.append("  DUP−");
        } else if (m.duplex == 2) {
            sb.append("  DUP+");
        }
        if (m.toneMode == 1) {
            sb.append("  T ").append(Ctcss.name(m.tone));
        } else if (m.toneMode == 2) {
            sb.append("  TSQL ").append(Ctcss.name(m.tsqlTone));
        }
        if (!m.name.isEmpty()) {
            sb.append("  ").append(m.name);
        }
        return sb.toString();
    }

    /** The selected channel in amber. */
    private void highlight() {
        RigState s = last;
        for (int i = 0; i < list.getChildCount(); i++) {
            TextView t = (TextView) list.getChildAt(i);
            MemoryChannel m = (MemoryChannel) t.getTag();
            boolean on = s != null && s.channelMode == RigState.MEMORY_MODE
                    && m.group == s.memoryGroup && m.channel == s.memoryChannel;
            t.setTextColor(context.getColor(on ? R.color.amber : R.color.text));
        }
    }

    private int firstStored() {
        for (int i = 0; i < CHANNELS; i++) {
            if (channels[i] != null) {
                return i;
            }
        }
        return 0;
    }

    private int firstFree() {
        for (int i = 1; i < CHANNELS; i++) {
            if (read[i] && channels[i] == null) {
                return i;
            }
        }
        return 1;
    }

    private void store() {
        final Rig r = host.rig();
        if (r == null || r.snapshot().frequency <= 0) {
            status.setText("Connect to the radio first.");
            return;
        }
        LinearLayout form = new LinearLayout(context);
        form.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dpi(context, 20);
        form.setPadding(pad, pad / 2, pad, 0);
        Controls.label(form, "Channel (00–99)");
        final EditText number = Controls.field(form, "", InputType.TYPE_CLASS_NUMBER);
        number.setText(String.format(Locale.US, "%02d", firstFree()));
        Controls.label(form, "Name");
        final EditText name = Controls.field(form, "Optional, up to 16 characters", InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        new AlertDialog.Builder(context)
                .setTitle(String.format(Locale.US, "Store %s in group %02d", Ui.formatFreq(r.snapshot().frequency),
                        group))
                .setView(form)
                .setPositiveButton("Store", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        int n;
                        try {
                            n = Integer.parseInt(number.getText().toString().trim());
                        } catch (NumberFormatException e) {
                            n = -1;
                        }
                        if (n < 0 || n >= CHANNELS) {
                            status.setText("A channel is 00 to 99.");
                            return;
                        }
                        storeAs(r, n, name.getText().toString());
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void storeAs(final Rig r, final int n, final String name) {
        if (channels[n] != null) {
            new AlertDialog.Builder(context)
                    .setMessage("Channel " + channels[n].number() + " holds " + describe(channels[n])
                            + ". Replace it?")
                    .setPositiveButton("Replace", new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface d, int which) {
                            write(r, n, name);
                        }
                    })
                    .setNegativeButton(android.R.string.cancel, null)
                    .show();
        } else {
            write(r, n, name);
        }
    }

    /** What is tuned now, as the radio shows it. */
    private void write(Rig r, int n, String name) {
        RigState s = r.snapshot();
        MemoryChannel m = new MemoryChannel(group, n, s.frequency, s.mode, s.filter, s.dataMode,
                s.split ? 0 : s.duplex, s.function(Function.TONE_SQUELCH), s.repeaterTone > 0 ? s.repeaterTone : 885,
                s.tsqlTone > 0 ? s.tsqlTone : 885, Math.max(0, s.duplexOffset), MemoryChannel.cleanName(name));
        changing = n;
        r.storeMemory(m);
        if (!loaded) {
            load(); // the read-back comes to the list's callback
        }
        status.setText("Storing channel " + m.number() + "…");
    }

    private void confirmClear(final MemoryChannel m) {
        new AlertDialog.Builder(context)
                .setMessage("Clear channel " + m.number() + " (" + describe(m) + ")?")
                .setPositiveButton("Clear", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        Rig r = host.rig();
                        if (r != null) {
                            changing = m.channel;
                            r.clearMemory(m.group, m.channel);
                        }
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    @Override
    public void update(RigState s) {
        last = s;
        modes.select(s.channelMode == RigState.VFO_MODE ? 0 : s.channelMode == RigState.MEMORY_MODE ? 1
                : s.channelMode == RigState.CALL_MODE ? 2 : -1);
        highlight();
    }
}
