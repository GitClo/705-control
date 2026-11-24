package sk.sochan.control705.ui;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.Toast;
import android.widget.ViewFlipper;

import sk.sochan.control705.R;
import sk.sochan.control705.app.AppSettings;
import sk.sochan.control705.lan.ConnectionSettings;
import sk.sochan.control705.radio.Region;

/**
 * First start: what the app does, how to set up the radio, the radio's
 * address and login, and the permissions. Ends with RESULT_OK so the main
 * screen connects right away.
 */
public class OnboardingActivity extends Activity {

    private static final int PAGE_CONNECTION = 2;
    private static final int REQ_PERMISSIONS = 1;

    private AppSettings settings;
    private ViewFlipper pages;
    private LinearLayout dots;
    private Button back;
    private Button next;
    private Button grant;
    private EditText host;
    private EditText user;
    private EditText password;
    private Spinner region;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_onboarding);
        Ui.edgeToEdge(this, findViewById(R.id.root));
        settings = new AppSettings(this);

        pages = findViewById(R.id.pages);
        dots = findViewById(R.id.dots);
        back = findViewById(R.id.back);
        next = findViewById(R.id.next);
        grant = findViewById(R.id.grant);
        host = findViewById(R.id.radio_host);
        user = findViewById(R.id.radio_user);
        password = findViewById(R.id.radio_password);
        region = findViewById(R.id.region);
        region.setSelection(settings.region().ordinal());

        if (settings.isConfigured()) {
            host.setText(settings.radioHost());
            user.setText(settings.radioUser());
            password.setText(settings.radioPassword());
        }
        for (int i = 0; i < pages.getChildCount(); i++) {
            View dot = new View(this);
            dot.setBackgroundResource(R.drawable.dot);
            // A plain View with wrap_content would take all the space it gets
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dpi(this, 8), Ui.dpi(this, 8));
            lp.setMargins(Ui.dpi(this, 4), 0, Ui.dpi(this, 4), 0);
            dots.addView(dot, lp);
        }

        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pages.showPrevious();
                updateButtons();
            }
        });
        next.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onNext();
            }
        });
        findViewById(R.id.use_ap).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                host.setText(ConnectionSettings.RADIO_AP_ADDRESS);
            }
        });
        grant.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO,
                        Manifest.permission.POST_NOTIFICATIONS}, REQ_PERMISSIONS);
            }
        });
        findViewById(R.id.battery).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                BatteryExemption.ask(OnboardingActivity.this);
            }
        });
        updateButtons();
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateGrantButton();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        updateGrantButton();
    }

    private void onNext() {
        int page = pages.getDisplayedChild();
        if (page == PAGE_CONNECTION) {
            if (host.getText().toString().trim().isEmpty() || user.getText().toString().trim().isEmpty()) {
                Toast.makeText(this, R.string.onb_missing_fields, Toast.LENGTH_SHORT).show();
                return;
            }
            settings.saveRadio(host.getText().toString(), user.getText().toString(), password.getText().toString());
            settings.setRegion(Region.values()[region.getSelectedItemPosition()]);
        }
        if (page == pages.getChildCount() - 1) {
            settings.setOnboarded();
            setResult(RESULT_OK);
            finish();
            return;
        }
        pages.showNext();
        updateButtons();
    }

    private void updateButtons() {
        int page = pages.getDisplayedChild();
        back.setVisibility(page == 0 ? View.INVISIBLE : View.VISIBLE);
        next.setText(page == pages.getChildCount() - 1 ? R.string.onb_finish : R.string.onb_next);
        for (int i = 0; i < dots.getChildCount(); i++) {
            View dot = dots.getChildAt(i);
            dot.setActivated(i == page);
            dot.getLayoutParams().width = Ui.dpi(this, i == page ? 24 : 8);
            dot.requestLayout();
        }
    }

    private void updateGrantButton() {
        boolean mic = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
        // Notifications need asking only from Android 13 on
        boolean notifications = Build.VERSION.SDK_INT < 33
                || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
        boolean granted = mic && notifications;
        grant.setEnabled(!granted);
        grant.setText(granted ? R.string.onb_granted : R.string.onb_grant);
    }
}
