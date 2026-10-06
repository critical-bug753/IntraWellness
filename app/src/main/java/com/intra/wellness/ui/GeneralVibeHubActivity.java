package com.intra.wellness.ui;

import android.content.Context;
import android.os.Bundle;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.intra.wellness.R;
import com.intra.wellness.utils.HapticHelper;

public class GeneralVibeHubActivity extends AppCompatActivity {
    private EditText noteInput;
    private TextView savedMessage;
    private MaterialButton saveButton;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_practice_reflect);
        noteInput = findViewById(R.id.etReflectNote);
        savedMessage = findViewById(R.id.tvReflectSaved);
        saveButton = findViewById(R.id.btnReflectComplete);
        ImageButton close = findViewById(R.id.btnClosePractice);
        close.setOnClickListener(v -> { HapticHelper.performTactileFeedback(v); finish(); });
        saveButton.setOnClickListener(v -> saveReflection());
    }

    private void saveReflection() {
        String note = noteInput.getText().toString().trim();
        if (note.isEmpty()) {
            Toast.makeText(this, "Add a few words before saving", Toast.LENGTH_SHORT).show();
            noteInput.requestFocus();
            return;
        }
        getSharedPreferences("intra_practice_reflections", MODE_PRIVATE).edit()
                .putString("latest_reflection", note)
                .putLong("latest_reflection_time", System.currentTimeMillis())
                .apply();
        ((InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE))
                .hideSoftInputFromWindow(noteInput.getWindowToken(), 0);
        HapticHelper.performTactileFeedback(saveButton);
        savedMessage.setVisibility(TextView.VISIBLE);
        saveButton.setText("Saved");
    }
}
