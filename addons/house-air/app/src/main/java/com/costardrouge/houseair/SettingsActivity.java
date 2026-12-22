package com.costardrouge.houseair;

import android.app.Activity;
import android.os.Bundle;
import android.text.InputType;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.security.GeneralSecurityException;

/** The broker, typed with the remote or pasted from the phone's remote app. The saved password is never shown. */
public final class SettingsActivity extends Activity {
    private LinearLayout page;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        // The password is on this screen while it is typed: keep it out of screenshots and casts.
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        Store store = new Store(this);
        page = MainActivity.page(this);
        EditText host = field(R.string.field_host, store.host(),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        EditText port = field(R.string.field_port, String.valueOf(store.port()), InputType.TYPE_CLASS_NUMBER);
        EditText user = field(R.string.field_user, store.user(),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        EditText password = field(R.string.field_password, "",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        if (store.hasPassword()) password.setHint(R.string.password_kept);
        CheckBox demo = new CheckBox(this);
        demo.setText(R.string.demo);
        demo.setChecked(store.demo());
        page.addView(demo);
        Button save = new Button(this);
        save.setText(R.string.save);
        save.setOnClickListener(v -> {
            int number;
            try {
                number = Integer.parseInt(port.getText().toString().trim());
            } catch (NumberFormatException e) {
                number = 0;
            }
            if (number < 1 || number > 65535) {
                port.requestFocus();
                return;
            }
            String typed = password.getText().toString();
            try {
                store.save(host.getText().toString().trim(), number, user.getText().toString().trim(),
                        typed.isEmpty() ? null : typed, demo.isChecked());
            } catch (GeneralSecurityException e) {
                Toast.makeText(this, e.getClass().getSimpleName(), Toast.LENGTH_LONG).show();
                return;
            }
            Feed.changed();
            finish();
        });
        page.addView(save);
    }

    private EditText field(int label, String value, int type) {
        TextView name = new TextView(this);
        name.setText(label);
        name.setTextSize(13);
        name.setTextColor(0xFF8B949E);
        page.addView(name);
        EditText edit = new EditText(this);
        edit.setInputType(type);
        edit.setSingleLine(true);
        edit.setText(value);
        edit.setSelection(value.length());   // Down leaves the field at once
        edit.setTextColor(0xFFFFFFFF);
        page.addView(edit);
        return edit;
    }
}
