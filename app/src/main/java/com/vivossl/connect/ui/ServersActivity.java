package com.vivossl.connect.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.vivossl.connect.R;
import com.vivossl.connect.data.ProfileStore;
import com.vivossl.connect.model.ServerProfile;

import java.util.List;

public class ServersActivity extends AppCompatActivity {
    private ProfileStore store;
    private RecyclerView recycler;
    private TextView tvEmpty;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_servers);
        store = new ProfileStore(this);
        recycler = findViewById(R.id.recyclerServers);
        tvEmpty = findViewById(R.id.tvEmptyServers);
        recycler.setLayoutManager(new LinearLayoutManager(this));

        findViewById(R.id.btnAddServer).setOnClickListener(v -> {
            ServerProfile p = new ServerProfile();
            p.name = "Servidor " + (store.getAll().size() + 1);
            store.upsert(p);
            loadServers();
            Toast.makeText(this, "Novo servidor criado e selecionado", Toast.LENGTH_SHORT).show();
        });

        loadServers();
    }

    private void loadServers() {
        List<ServerProfile> items = store.getAll();
        String activeId = store.getActiveId();
        tvEmpty.setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);
        recycler.setAdapter(new Adapter(items, activeId));
    }

    private class Adapter extends RecyclerView.Adapter<Adapter.VH> {
        private final List<ServerProfile> items;
        private final String activeId;

        Adapter(List<ServerProfile> items, String activeId) {
            this.items = items;
            this.activeId = activeId;
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_server, parent, false);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int position) {
            ServerProfile p = items.get(position);
            boolean active = p.id != null && p.id.equals(activeId);
            h.tvTitle.setText(p.name + (active ? " (Ativo)" : ""));
            String cat = (p.category != null && !p.category.trim().isEmpty()) ? p.category + " · " : "";
            h.tvSub.setText(cat + p.mode + " · " + p.getEffectiveHost() + ":" + p.getEffectivePort()
                    + (p.getEffectiveSni().isEmpty() ? "" : " · SNI: " + p.getEffectiveSni()));
            h.btnSelect.setOnClickListener(v -> {
                store.setActiveId(p.id);
                finish();
            });
            h.btnDelete.setOnClickListener(v -> {
                store.delete(p.id);
                loadServers();
            });
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        class VH extends RecyclerView.ViewHolder {
            final TextView tvTitle, tvSub;
            final Button btnSelect, btnDelete;
            VH(@NonNull View v) {
                super(v);
                tvTitle = v.findViewById(R.id.tvServerTitle);
                tvSub = v.findViewById(R.id.tvServerSub);
                btnSelect = v.findViewById(R.id.btnSelectServer);
                btnDelete = v.findViewById(R.id.btnDeleteServer);
            }
        }
    }
}
