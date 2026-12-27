package com.wl.orders;

import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.format.DateUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;
import org.json.JSONArray;
import org.json.JSONObject;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/** Home > Store Sales: every bill sold in the shop. Tapping one opens StoreSaleActivity. */
public class StoreSalesActivity extends AppCompatActivity {
    private static final int[][] COLORS = {
            {R.color.tile_blue_bg, R.color.tile_blue_fg},
            {R.color.tile_peach_bg, R.color.tile_peach_fg},
            {R.color.tile_green_bg, R.color.tile_green_fg},
            {R.color.tile_lilac_bg, R.color.tile_lilac_fg},
    };

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable search = this::load;
    private JSONArray sales = new JSONArray();
    private QrManager manager;
    private SwipeRefreshLayout refresh;
    private TextView empty;
    private EditText input;
    private long from = 0, to = 0;   // unix seconds, 0 = not chosen
    private int request = 0;   // so a slow old search can't replace a newer one

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_store_sales);
        manager = new QrManager(this, new SessionManager(this).getToken());
        refresh = findViewById(R.id.swipeRefresh);
        refresh.setColorSchemeResources(R.color.home_blue);
        refresh.setOnRefreshListener(this::load);
        empty = findViewById(R.id.emptyView);
        RecyclerView list = findViewById(R.id.ordersRecyclerView);
        list.setLayoutManager(new LinearLayoutManager(this));
        list.setAdapter(adapter);

        input = findViewById(R.id.searchInput);
        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable s) {
                handler.removeCallbacks(search);
                handler.postDelayed(search, 400);
            }
        });

        findViewById(R.id.filterStart).setOnClickListener(v -> pick(true));
        findViewById(R.id.filterEnd).setOnClickListener(v -> pick(false));
        findViewById(R.id.filterClear).setOnClickListener(v -> {
            from = 0;
            to = 0;
            showFilter();
            load();
        });
        if (state != null) {
            from = state.getLong("from");
            to = state.getLong("to");
        }
        showFilter();

        findViewById(R.id.backButton).setOnClickListener(v -> finish());
        findViewById(R.id.moreButton).setOnClickListener(v -> {
            PopupMenu menu = new PopupMenu(this, v);
            menu.getMenu().add("Refresh");
            menu.setOnMenuItemClickListener(item -> {
                load();
                return true;
            });
            menu.show();
        });
        findViewById(R.id.navHome).setOnClickListener(v -> finish());
        findViewById(R.id.navScan).setOnClickListener(v -> startActivity(new Intent(this, QrScanActivity.class)));
        findViewById(R.id.navPeople).setOnClickListener(v -> startActivity(new Intent(this, PeopleActivity.class)));
        findViewById(R.id.navReports).setOnClickListener(v -> startActivity(new Intent(this, ReportsActivity.class)));
    }

    @Override
    protected void onResume() {
        super.onResume();
        load();
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacks(search);
        super.onDestroy();
    }

    private void load() {
        final int mine = ++request;
        refresh.setRefreshing(true);
        manager.storeSales(input.getText().toString().trim(), from, to, new ApiCallback() {
            @Override
            public void onSuccess(JSONObject response) {
                if (mine != request) return;
                refresh.setRefreshing(false);
                JSONArray result = response.optJSONArray("sales");
                if (result == null) {
                    Toast.makeText(StoreSalesActivity.this,
                            response.optString("message", "Couldn't load sales"), Toast.LENGTH_LONG).show();
                    return;
                }
                sales = result;
                adapter.notifyDataSetChanged();
                empty.setText(input.length() == 0 && from == 0 && to == 0 ? "No sales yet" : "No matching sales");
                empty.setVisibility(sales.length() == 0 ? View.VISIBLE : View.GONE);
            }

            @Override
            public void onError(String message) {
                if (mine != request) return;
                refresh.setRefreshing(false);
                Toast.makeText(StoreSalesActivity.this, message, Toast.LENGTH_LONG).show();
            }
        });
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle out) {
        super.onSaveInstanceState(out);
        out.putLong("from", from);
        out.putLong("to", to);
    }

    /** Date first, then time. Skipping the time means the whole day (00:00 or 23:59). */
    private void pick(boolean start) {
        Calendar c = Calendar.getInstance();
        long current = start ? from : to;
        if (current > 0) c.setTimeInMillis(current * 1000L);
        new DatePickerDialog(this, (view, year, month, day) -> {
            c.set(year, month, day);
            int hour = current > 0 ? c.get(Calendar.HOUR_OF_DAY) : start ? 0 : 23;
            int minute = current > 0 ? c.get(Calendar.MINUTE) : start ? 0 : 59;
            TimePickerDialog time = new TimePickerDialog(this,
                    (picker, h, m) -> apply(start, c, h, m), hour, minute, false);
            time.setOnCancelListener(d -> apply(start, c, start ? 0 : 23, start ? 0 : 59));
            time.show();
        }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show();
    }

    private void apply(boolean start, Calendar c, int hour, int minute) {
        c.set(Calendar.HOUR_OF_DAY, hour);
        c.set(Calendar.MINUTE, minute);
        c.set(Calendar.SECOND, start ? 0 : 59);   // the end minute is included
        long value = c.getTimeInMillis() / 1000L;
        if (start ? to > 0 && value > to : from > 0 && value < from) {
            Toast.makeText(this, "Start must be before end", Toast.LENGTH_LONG).show();
            return;
        }
        if (start) from = value;
        else to = value;
        showFilter();
        load();
    }

    private void showFilter() {
        SimpleDateFormat format = new SimpleDateFormat("d MMM yyyy\nh:mm a", Locale.US);
        ((TextView) findViewById(R.id.filterStart)).setText(
                from == 0 ? "Start date & time" : format.format(new Date(from * 1000L)));
        ((TextView) findViewById(R.id.filterEnd)).setText(
                to == 0 ? "End date & time" : format.format(new Date(to * 1000L)));
        findViewById(R.id.filterClear).setVisibility(from == 0 && to == 0 ? View.GONE : View.VISIBLE);
    }

    /** Today: "7:34 PM". Earlier days: "26 Dec, 7:34 PM". */
    private static String when(long seconds) {
        Date date = new Date(seconds * 1000L);
        String pattern = DateUtils.isToday(date.getTime()) ? "h:mm a" : "d MMM, h:mm a";
        return new SimpleDateFormat(pattern, Locale.US).format(date);
    }

    private final RecyclerView.Adapter<Row> adapter = new RecyclerView.Adapter<Row>() {
        @NonNull
        @Override
        public Row onCreateViewHolder(@NonNull ViewGroup parent, int type) {
            return new Row(LayoutInflater.from(parent.getContext()).inflate(R.layout.item_order, parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull Row row, int position) {
            JSONObject sale = sales.optJSONObject(position);
            String name = sale.optString("name").isEmpty() ? "Walk-in customer" : sale.optString("name");
            int[] color = COLORS[(name.hashCode() & 0x7fffffff) % COLORS.length];
            TextView avatar = row.itemView.findViewById(R.id.orderAvatar);
            avatar.setText(OrderAdapter.initials(name));
            avatar.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(StoreSalesActivity.this, color[0])));
            avatar.setTextColor(ContextCompat.getColor(StoreSalesActivity.this, color[1]));
            ((TextView) row.itemView.findViewById(R.id.orderCustomer)).setText(name);
            int items = sale.optInt("items");
            ((TextView) row.itemView.findViewById(R.id.orderMeta)).setText(
                    sale.optString("code") + " \u00B7 " + items + (items == 1 ? " item" : " items"));
            ((TextView) row.itemView.findViewById(R.id.orderTotal)).setText(Format.moneyFixed(sale.optString("total")));
            TextView time = row.itemView.findViewById(R.id.orderStatus);   // the pill's place, shown as plain text
            time.setBackground(null);
            time.setPadding(0, 0, 0, 0);
            time.setTextColor(ContextCompat.getColor(StoreSalesActivity.this, R.color.home_nav_inactive));
            time.setText(when(sale.optLong("sold_at")));
            row.itemView.setOnClickListener(v -> startActivity(
                    new Intent(StoreSalesActivity.this, StoreSaleActivity.class).putExtra("sale_id", sale.optInt("id"))));
        }

        @Override
        public int getItemCount() {
            return sales.length();
        }
    };

    private static final class Row extends RecyclerView.ViewHolder {
        Row(View view) {
            super(view);
        }
    }
}
