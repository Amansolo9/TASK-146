package com.eaglepoint.campus.ui.login;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.eaglepoint.campus.CampusApp;
import com.eaglepoint.campus.R;
import com.eaglepoint.campus.domain.Result;
import com.eaglepoint.campus.domain.usecase.LoginUseCase;
import com.eaglepoint.campus.ui.main.MainActivity;

public class LoginActivity extends AppCompatActivity {
    @Override protected void onCreate(Bundle s) {
        super.onCreate(s);
        setContentView(R.layout.activity_login);
        EditText u = findViewById(R.id.username);
        EditText p = findViewById(R.id.password);
        Button b = findViewById(R.id.loginBtn);
        TextView st = findViewById(R.id.status);
        b.setOnClickListener(v -> CampusApp.get().io().execute(() -> {
            LoginUseCase uc = new LoginUseCase(CampusApp.get().db().users());
            Result<?> r = uc.run(u.getText().toString().trim(), p.getText().toString());
            runOnUiThread(() -> {
                if (r.ok) {
                    startActivity(new Intent(this, MainActivity.class));
                    finish();
                } else st.setText(r.error.code + ": " + r.error.message);
            });
        }));
    }
}
