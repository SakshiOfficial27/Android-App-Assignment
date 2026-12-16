package com.gt.contactsync;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.*;
import android.widget.*;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.*;
import java.util.*;

/** One list screen for records, contacts and (admin only) users. */
public class ListActivity extends BaseActivity {
    private static final String[] CATEGORIES = {"Work", "Personal", "Other"};
    private final List<DocumentSnapshot> all = new ArrayList<>(), shown = new ArrayList<>();
    private final Adapter adapter = new Adapter();
    private String type;
    private EditText search;
    private Spinner filter;
    private ListenerRegistration listener;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (FirebaseAuth.getInstance().getCurrentUser() == null) { openLogin(); return; }
        setContentView(R.layout.activity_list);
        type = getIntent().getStringExtra("type");
        setTitle(type.substring(0, 1).toUpperCase() + type.substring(1));
        search = findViewById(R.id.search);
        filter = findViewById(R.id.filter);
        String[] options = type.equals("records") ? new String[]{"All", "Work", "Personal", "Other"}
                : type.equals("users") ? new String[]{"All", "admin", "user"}
                : new String[]{"All", "A-M", "N-Z"};
        filter.setAdapter(new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_dropdown_item, options));
        filter.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onItemSelected(AdapterView<?> p, View v, int pos, long id) { apply(); }
            public void onNothingSelected(AdapterView<?> p) { }
        });
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { apply(); }
            public void afterTextChanged(Editable s) { }
        });
        RecyclerView list = findViewById(R.id.list);
        list.setLayoutManager(new LinearLayoutManager(this));
        list.setAdapter(adapter);
        if (type.equals("records")) {
            findViewById(R.id.add).setVisibility(View.VISIBLE);
            findViewById(R.id.add).setOnClickListener(v -> edit(null));
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (FirebaseAuth.getInstance().getCurrentUser() == null) return;
        busy(true);
        if (!type.equals("users")) { listen(userDoc().collection(type)); return; }
        userDoc().get(Source.SERVER).addOnSuccessListener(d -> {
            if ("admin".equals(d.getString("role")))
                listen(FirebaseFirestore.getInstance().collection("users"));
            else { toast("Admins only"); finish(); }
        }).addOnFailureListener(e -> { toast(e.getMessage()); finish(); });
    }

    private void listen(CollectionReference source) {
        listener = source.addSnapshotListener(this, (snapshot, error) -> {
            busy(false);
            if (error != null) { toast(error.getMessage()); return; }
            all.clear();
            all.addAll(snapshot.getDocuments());
            apply();
        });
    }

    @Override
    protected void onStop() {
        if (listener != null) listener.remove();
        super.onStop();
    }

    private String title(DocumentSnapshot d) {
        return String.valueOf(d.get(type.equals("users") ? "username" : "title"));
    }

    private String subtitle(DocumentSnapshot d) {
        if (type.equals("users")) return d.getString("email") + " • " + d.getString("role");
        if (type.equals("records")) return d.getString("category") + " • " + d.getString("details");
        return d.getString("details");
    }

    private void apply() {
        String query = search.getText().toString().toLowerCase();
        String choice = String.valueOf(filter.getSelectedItem());
        shown.clear();
        for (DocumentSnapshot d : all) {
            boolean match = (title(d) + " " + subtitle(d)).toLowerCase().contains(query);
            if (!choice.equals("All")) {
                if (type.equals("records")) match &= choice.equals(d.getString("category"));
                else if (type.equals("users")) match &= choice.equals(d.getString("role"));
                else match &= title(d).toUpperCase().matches(choice.equals("A-M") ? "^[A-M].*" : "^[N-Z].*");
            }
            if (match) shown.add(d);
        }
        shown.sort((a, b) -> title(a).compareToIgnoreCase(title(b)));
        adapter.notifyDataSetChanged();
    }

    private void open(DocumentSnapshot d) {
        if (type.equals("records")) {
            new AlertDialog.Builder(this).setTitle(title(d)).setMessage(subtitle(d))
                    .setPositiveButton("Edit", (x, w) -> edit(d))
                    .setNegativeButton("Delete", (x, w) -> confirmDelete(d))
                    .setNeutralButton("Close", null).show();
        } else if (type.equals("users")) {
            if (d.getId().equals(FirebaseAuth.getInstance().getUid())) {
                toast("You cannot change your own role");
                return;
            }
            String role = "admin".equals(d.getString("role")) ? "user" : "admin";
            new AlertDialog.Builder(this).setMessage("Make " + title(d) + " " + role + "?")
                    .setPositiveButton("Yes", (x, w) -> track(d.getReference().update("role", role)))
                    .setNegativeButton("No", null).show();
        }
    }

    private void confirmDelete(DocumentSnapshot d) {
        new AlertDialog.Builder(this).setTitle("Delete record?")
                .setMessage("\"" + title(d) + "\" will be permanently removed.")
                .setPositiveButton("Delete", (x, w) -> track(d.getReference().delete()))
                .setNegativeButton("Cancel", null).show();
    }

    private void edit(DocumentSnapshot d) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(48, 16, 48, 0);
        EditText name = new EditText(this), details = new EditText(this);
        Spinner category = new Spinner(this);
        category.setAdapter(new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_dropdown_item, CATEGORIES));
        name.setHint("Title");
        details.setHint("Details");
        if (d != null) {
            name.setText(d.getString("title"));
            details.setText(d.getString("details"));
            category.setSelection(Math.max(0, Arrays.asList(CATEGORIES).indexOf(d.getString("category"))));
        }
        box.addView(name);
        box.addView(details);
        box.addView(category);
        new AlertDialog.Builder(this).setTitle(d == null ? "Add record" : "Edit record").setView(box)
                .setPositiveButton("Save", (x, w) -> {
                    String value = name.getText().toString().trim();
                    if (value.isEmpty()) { toast("Title is required"); return; }
                    Map<String, Object> data = new HashMap<>();
                    data.put("title", value);
                    data.put("details", details.getText().toString().trim());
                    data.put("category", category.getSelectedItem());
                    track((d == null ? userDoc().collection("records").document()
                            : d.getReference()).set(data));
                })
                .setNegativeButton("Cancel", null).show();
    }

    private void track(com.google.android.gms.tasks.Task<Void> task) {
        busy(true);
        task.addOnCompleteListener(this, t -> {
            busy(false);
            if (!t.isSuccessful()) toast(t.getException().getMessage());
        });
    }

    private class Adapter extends RecyclerView.Adapter<Holder> {
        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new Holder(LayoutInflater.from(parent.getContext())
                    .inflate(android.R.layout.simple_list_item_2, parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull Holder h, int position) {
            DocumentSnapshot d = shown.get(position);
            ((TextView) h.itemView.findViewById(android.R.id.text1)).setText(title(d));
            ((TextView) h.itemView.findViewById(android.R.id.text2)).setText(subtitle(d));
            h.itemView.setOnClickListener(v -> open(d));
        }

        @Override
        public int getItemCount() {
            return shown.size();
        }
    }

    private static class Holder extends RecyclerView.ViewHolder {
        Holder(View v) { super(v); }
    }
}
