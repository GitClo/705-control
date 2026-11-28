package sk.sochan.control705.ui;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

import sk.sochan.control705.R;
import sk.sochan.control705.app.AppSettings;
import sk.sochan.control705.logbook.WavelogClient;
import sk.sochan.control705.radio.Region;
import sk.sochan.control705.radiotest.RadioTestActivity;

/** Radio address and login, audio, Wavelog and phone options, and the way to the tools. */
public class SettingsActivity extends Activity {

    private AppSettings settings;
    private EditText radioHost;
    private EditText radioPort;
    private EditText radioUser;
    private EditText radioPassword;
    private Spinner region;
    private Spinner sampleRate;
    private EditText txLatency;
    private Switch keepScreenOn;
    private Switch pttToggle;
    private Switch wavelogEnabled;
    private EditText wavelogUrl;
    private EditText wavelogKey;
    private EditText wavelogRadio;
    private TextView wavelogResult;
    private Spinner wavelogStation;
    /** What the station spinner shows: ids and labels, 0 = none chosen. */
    private final List<Integer> stationIds = new ArrayList<>();
    private final List<String> stationNames = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);
        Ui.edgeToEdge(this, findViewById(R.id.root));
        Ui.topBar(this, R.string.settings_title);
        settings = new AppSettings(this);

        radioHost = findViewById(R.id.radio_host);
        radioPort = findViewById(R.id.radio_port);
        radioUser = findViewById(R.id.radio_user);
        radioPassword = findViewById(R.id.radio_password);
        region = findViewById(R.id.region);
        sampleRate = findViewById(R.id.sample_rate);
        txLatency = findViewById(R.id.tx_latency);
        keepScreenOn = findViewById(R.id.keep_screen_on);
        pttToggle = findViewById(R.id.ptt_toggle);
        wavelogEnabled = findViewById(R.id.wavelog_enabled);
        wavelogUrl = findViewById(R.id.wavelog_url);
        wavelogKey = findViewById(R.id.wavelog_key);
        wavelogRadio = findViewById(R.id.wavelog_radio);
        wavelogResult = findViewById(R.id.wavelog_result);
        wavelogStation = findViewById(R.id.wavelog_station);

        radioHost.setText(settings.radioHost());
        radioPort.setText(settings.radioPort());
        radioUser.setText(settings.radioUser());
        radioPassword.setText(settings.radioPassword());
        region.setSelection(settings.region().ordinal());
        txLatency.setText(settings.txLatency());
        keepScreenOn.setChecked(settings.keepScreenOn());
        pttToggle.setChecked(settings.pttToggle());
        wavelogEnabled.setChecked(settings.wavelogEnabled());
        wavelogUrl.setText(settings.wavelogUrl());
        wavelogKey.setText(settings.wavelogKey());
        wavelogRadio.setText(settings.wavelogRadioName());
        if (settings.wavelogStationId() > 0) {
            stationIds.add(settings.wavelogStationId());
            stationNames.add(settings.wavelogStationName());
        } else {
            stationIds.add(0);
            stationNames.add(getString(R.string.wavelog_no_station));
        }
        showStations(settings.wavelogStationId());
        @SuppressWarnings("unchecked")
        ArrayAdapter<CharSequence> rates = (ArrayAdapter<CharSequence>) sampleRate.getAdapter();
        sampleRate.setSelection(Math.max(rates.getPosition(settings.sampleRate()), 0));

        findViewById(R.id.save).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                save();
            }
        });
        findViewById(R.id.wavelog_test).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                testWavelog();
            }
        });
        findViewById(R.id.battery).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                BatteryExemption.ask(SettingsActivity.this);
            }
        });
        openOnClick(R.id.diagnostics, DiagnosticsActivity.class, false);
        openOnClick(R.id.radio_test, RadioTestActivity.class, false);
        openOnClick(R.id.onboarding, OnboardingActivity.class, true);
    }

    private void openOnClick(int button, final Class<? extends Activity> screen, final boolean finish) {
        findViewById(button).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(SettingsActivity.this, screen));
                if (finish) {
                    finish();
                }
            }
        });
    }

    private void showStations(int selectedId) {
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, stationNames);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        wavelogStation.setAdapter(adapter);
        wavelogStation.setSelection(Math.max(0, stationIds.indexOf(selectedId)));
    }

    /** Tries the address and key as typed, before saving, and loads the station locations. */
    private void testWavelog() {
        final WavelogClient client = new WavelogClient(wavelogUrl.getText().toString(),
                wavelogKey.getText().toString());
        wavelogResult.setText(R.string.wavelog_testing);
        new Thread(new Runnable() {
            @Override
            public void run() {
                String text;
                List<WavelogClient.Station> stations = null;
                try {
                    String version = client.version();
                    stations = client.stations();
                    text = getString(R.string.wavelog_ok, version, stations.size());
                } catch (Exception e) {
                    text = getString(R.string.wavelog_failed, e.getMessage());
                }
                final String result = text;
                final List<WavelogClient.Station> found = stations;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        wavelogResult.setText(result);
                        if (found != null && !found.isEmpty()) {
                            int selected = stationIds.get(wavelogStation.getSelectedItemPosition());
                            stationIds.clear();
                            stationNames.clear();
                            for (WavelogClient.Station st : found) {
                                stationIds.add(st.id);
                                stationNames.add(st.toString());
                            }
                            showStations(selected);
                        }
                    }
                });
            }
        }, "wavelog-test").start();
    }

    private void save() {
        settings.saveAll(radioHost.getText().toString(), radioPort.getText().toString(),
                radioUser.getText().toString(), radioPassword.getText().toString(),
                sampleRate.getSelectedItem().toString(), txLatency.getText().toString(),
                keepScreenOn.isChecked(), pttToggle.isChecked());
        settings.setRegion(Region.values()[region.getSelectedItemPosition()]);
        int station = wavelogStation.getSelectedItemPosition();
        settings.saveWavelog(wavelogEnabled.isChecked(), wavelogUrl.getText().toString(),
                wavelogKey.getText().toString(), wavelogRadio.getText().toString(), stationIds.get(station),
                stationIds.get(station) > 0 ? stationNames.get(station) : "");
        Toast.makeText(this, R.string.saved, Toast.LENGTH_LONG).show();
        finish();
    }
}
