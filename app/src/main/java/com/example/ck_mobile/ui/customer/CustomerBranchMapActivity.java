package com.example.ck_mobile.ui.customer;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Looper;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.View;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.app.ActivityCompat;

import com.example.ck_mobile.R;
import com.example.ck_mobile.repository.BankDataRepository;
import com.example.ck_mobile.ui.base.BaseSecureActivity;
import com.example.ck_mobile.utils.AuthSessionHelper;
import com.google.android.material.button.MaterialButton;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

public class CustomerBranchMapActivity extends BaseSecureActivity {

    private static final int PERMISSION_REQUEST_LOCATION = 1002;
    // Default location fallback: TDTU Campus, District 7, HCMC
    private static final double DEFAULT_LAT = 10.73266;
    private static final double DEFAULT_LNG = 106.69977;

    private BankDataRepository repository;
    private final List<BankDataRepository.BranchRecord> branches = new ArrayList<>();
    private BankDataRepository.BranchRecord selectedBranch;

    private TextView tvStatus;
    private TextView tvBranchName;
    private TextView tvBranchAddress;
    private TextView tvBranchHours;
    private TextView tvBranchPhone;
    private EditText etSearch;

    private WebView mapWebView;
    private LocationManager locationManager;
    private double userLat = DEFAULT_LAT;
    private double userLng = DEFAULT_LNG;
    private boolean hasGpsLocation = false;
    private String currentFilterType = "ALL";

    @Override
    protected String getRequiredRole() {
        return AuthSessionHelper.ROLE_CUSTOMER;
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_branch_map);

        repository = new BankDataRepository();
        locationManager = (LocationManager) getSystemService(Context.LOCATION_SERVICE);

        tvStatus = findViewById(R.id.tv_branch_firestore_status);
        tvBranchName = findViewById(R.id.tv_branch_detail_name);
        tvBranchAddress = findViewById(R.id.tv_branch_detail_address);
        tvBranchHours = findViewById(R.id.tv_branch_detail_hours);
        tvBranchPhone = findViewById(R.id.tv_branch_detail_phone);
        etSearch = findViewById(R.id.et_search);
        mapWebView = findViewById(R.id.map_web_view);

        CustomerNavigation.bind(this);

        View back = findViewById(R.id.btn_back);
        if (back != null) back.setOnClickListener(v -> finish());

        View listView = findViewById(R.id.btn_list_view);
        if (listView != null) listView.setOnClickListener(v -> showBranchList());

        if (etSearch != null) {
            etSearch.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                    filterAndRenderBranches(s == null ? "" : s.toString());
                }
                @Override public void afterTextChanged(Editable s) {}
            });
        }

        setupMapView();
        bindFilterChips();
        bindActionButtons();
        bindMapMarkers();
        checkLocationPermission();
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void setupMapView() {
        if (mapWebView == null) return;

        WebSettings settings = mapWebView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(true);
        settings.setAllowContentAccess(true);
        settings.setUserAgentString("TDTBankSovereignMobileApp/1.0 (Android Mobile App; com.example.ck_mobile)");

        mapWebView.setWebViewClient(new WebViewClient());
        mapWebView.addJavascriptInterface(new MapAppInterface(), "AndroidMap");

        View btnZoomIn = findViewById(R.id.btn_zoom_in);
        View btnZoomOut = findViewById(R.id.btn_zoom_out);
        View btnMyLocationCard = findViewById(R.id.btn_map_my_location);

        if (btnZoomIn != null) {
            btnZoomIn.setOnClickListener(v ->
                    mapWebView.evaluateJavascript("if(window.map) map.zoomIn();", null));
        }

        if (btnZoomOut != null) {
            btnZoomOut.setOnClickListener(v ->
                    mapWebView.evaluateJavascript("if(window.map) map.zoomOut();", null));
        }

        if (btnMyLocationCard != null) {
            btnMyLocationCard.setOnClickListener(v -> {
                fetchGpsLocation();
                recalculateDistancesAndSort();
                mapWebView.evaluateJavascript("if(window.map && window.featureGroup && window.featureGroup.getBounds().isValid()) { map.fitBounds(window.featureGroup.getBounds().pad(0.2)); } else if (window.map) { map.setView([" + userLat + "," + userLng + "], 13); }", null);
                Toast.makeText(this, "Đã định vị về vị trí GPS của bạn!", Toast.LENGTH_SHORT).show();
            });
        }
    }

    public class MapAppInterface {
        @JavascriptInterface
        public void onBranchSelected(String branchId) {
            runOnUiThread(() -> {
                for (BankDataRepository.BranchRecord b : branches) {
                    if (b.id != null && b.id.equals(branchId)) {
                        bindBranch(b);
                        break;
                    }
                }
            });
        }
    }

    private void renderInteractiveMap(List<BankDataRepository.BranchRecord> activeBranches) {
        if (mapWebView == null) return;
        List<BankDataRepository.BranchRecord> renderList = (activeBranches != null) ? activeBranches : branches;

        StringBuilder markersJs = new StringBuilder();

        // Custom Leaflet DivIcon styling for TDT Bank Pins
        markersJs.append("var bankIcon = L.divIcon({\n")
                .append("  className: 'custom-bank-pin',\n")
                .append("  html: \"<div style='background-color:#7B0049;color:#FFFFFF;padding:5px 8px;border-radius:12px;font-weight:bold;font-size:10px;box-shadow:0 2px 6px rgba(0,0,0,0.35);border:1.5px solid #FFFFFF;white-space:nowrap;'>🏦 TDT Bank</div>\",\n")
                .append("  iconSize: [100, 28],\n")
                .append("  iconAnchor: [50, 14]\n")
                .append("});\n\n");

        markersJs.append("var atmIcon = L.divIcon({\n")
                .append("  className: 'custom-atm-pin',\n")
                .append("  html: \"<div style='background-color:#1565C0;color:#FFFFFF;padding:5px 8px;border-radius:12px;font-weight:bold;font-size:10px;box-shadow:0 2px 6px rgba(0,0,0,0.35);border:1.5px solid #FFFFFF;white-space:nowrap;'>🏧 ATM 24/7</div>\",\n")
                .append("  iconSize: [90, 28],\n")
                .append("  iconAnchor: [45, 14]\n")
                .append("});\n\n");

        markersJs.append("var featureGroup = L.featureGroup();\n");
        markersJs.append("window.featureGroup = featureGroup;\n\n");

        // 1. User GPS Pulse Marker
        markersJs.append("var userCircle = L.circle([").append(userLat).append(", ").append(userLng)
                .append("], {color: '#1565C0', fillColor: '#1E88E5', fillOpacity: 0.2, radius: 300}).addTo(featureGroup);\n");
        markersJs.append("var userMarker = L.circleMarker([").append(userLat).append(", ").append(userLng)
                .append("], {radius: 9, color: '#FFFFFF', weight: 3, fillColor: '#1565C0', fillOpacity: 1}).addTo(featureGroup)")
                .append(".bindPopup('<b>📍 Vị trí GPS của bạn</b>');\n\n");

        // 2. Branch & ATM Markers from Active List
        for (BankDataRepository.BranchRecord b : renderList) {
            double lat = b.latitude != 0 ? b.latitude : DEFAULT_LAT;
            double lng = b.longitude != 0 ? b.longitude : DEFAULT_LNG;

            String safeName = TextUtils.isEmpty(b.name) ? "Chi nhánh TDT Bank" : b.name.replace("'", "\\'");
            String safeAddr = TextUtils.isEmpty(b.address) ? "" : b.address.replace("'", "\\'");
            String safeId = b.id != null ? b.id : "";
            boolean isAtm = safeName.toLowerCase(Locale.ROOT).contains("atm");
            String iconVar = isAtm ? "atmIcon" : "bankIcon";

            markersJs.append("var m_").append(safeId.replace("-", "_")).append(" = L.marker([")
                    .append(lat).append(", ").append(lng).append("], {icon: ").append(iconVar).append("}).addTo(featureGroup);\n");
            markersJs.append("m_").append(safeId.replace("-", "_"))
                    .append(".bindPopup('<b>🏦 ").append(safeName).append("</b><br>📍 ").append(safeAddr).append("');\n");
            markersJs.append("m_").append(safeId.replace("-", "_"))
                    .append(".on('click', function() { AndroidMap.onBranchSelected('").append(safeId).append("'); });\n");
        }

        markersJs.append("featureGroup.addTo(map);\n");
        markersJs.append("if (featureGroup.getBounds().isValid()) {\n");
        markersJs.append("  map.fitBounds(featureGroup.getBounds().pad(0.25));\n");
        markersJs.append("}\n");

        String html = "<!DOCTYPE html>\n" +
                "<html><head>\n" +
                "<meta name='viewport' content='width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no' />\n" +
                "<link rel='stylesheet' href='https://unpkg.com/leaflet@1.9.4/dist/leaflet.css' />\n" +
                "<script src='https://unpkg.com/leaflet@1.9.4/dist/leaflet.js'></script>\n" +
                "<style>\n" +
                "  html, body, #map { width: 100%; height: 100%; margin: 0; padding: 0; background: #EAECEE; }\n" +
                "  .leaflet-control-zoom, .leaflet-control-attribution, .leaflet-bottom { display: none !important; pointer-events: none !important; }\n" +
                "</style>\n" +
                "</head><body>\n" +
                "<div id='map'></div>\n" +
                "<script>\n" +
                "  var map = L.map('map', {zoomControl: false, attributionControl: false}).setView([" + userLat + ", " + userLng + "], 13);\n" +
                "  window.map = map;\n" +
                "  L.tileLayer('https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/{z}/{y}/{x}', {\n" +
                "    maxZoom: 19\n" +
                "  }).addTo(map);\n" +
                "  " + markersJs.toString() + "\n" +
                "</script>\n" +
                "</body></html>";

        mapWebView.loadDataWithBaseURL("https://cartocdn.com", html, "text/html", "UTF-8", null);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (hasLocationPermission()) {
            fetchGpsLocation();
            if (repository != null) loadBranches();
        }
    }

    private boolean hasLocationPermission() {
        return ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                || ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    private void checkLocationPermission() {
        if (!hasLocationPermission()) {
            showPermissionRequiredDialog();
        } else {
            fetchGpsLocation();
            loadBranches();
        }
    }

    private void showPermissionRequiredDialog() {
        new AlertDialog.Builder(this)
                .setTitle("Cần cấp quyền vị trí GPS")
                .setMessage("TDT Bank Sovereign cần quyền truy cập Vị trí GPS để định vị và tính khoảng cách chính xác đến các Chi nhánh & Cây ATM gần nhất quanh bạn.")
                .setCancelable(false)
                .setPositiveButton("CẤP QUYỀN VỊ TRÍ GPS", (dialog, which) -> ActivityCompat.requestPermissions(
                        CustomerBranchMapActivity.this,
                        new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION},
                        PERMISSION_REQUEST_LOCATION
                ))
                .setNegativeButton("ĐÓNG MÀN HÌNH", (dialog, which) -> finish())
                .show();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == PERMISSION_REQUEST_LOCATION) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                Toast.makeText(this, "Đã cấp quyền GPS thành công!", Toast.LENGTH_SHORT).show();
                fetchGpsLocation();
                loadBranches();
            } else {
                Toast.makeText(this, "Cần quyền GPS để mở tính năng Bản đồ Chi nhánh.", Toast.LENGTH_LONG).show();
                showPermissionRequiredDialog();
            }
        }
    }

    private void fetchGpsLocation() {
        if (!hasLocationPermission() || locationManager == null) return;

        try {
            Location lastKnownGps = locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER);
            Location lastKnownNet = locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER);

            Location bestLocation = lastKnownGps != null ? lastKnownGps : lastKnownNet;
            if (bestLocation != null) {
                userLat = bestLocation.getLatitude();
                userLng = bestLocation.getLongitude();
                hasGpsLocation = true;
            }

            if (locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                locationManager.requestSingleUpdate(LocationManager.GPS_PROVIDER, new LocationListener() {
                    @Override
                    public void onLocationChanged(@NonNull Location location) {
                        userLat = location.getLatitude();
                        userLng = location.getLongitude();
                        hasGpsLocation = true;
                        recalculateDistancesAndSort();
                    }
                    @Override public void onStatusChanged(String provider, int status, Bundle extras) {}
                    @Override public void onProviderEnabled(@NonNull String provider) {}
                    @Override public void onProviderDisabled(@NonNull String provider) {}
                }, Looper.getMainLooper());
            }
        } catch (SecurityException ignored) {
            hasGpsLocation = false;
        }
    }

    private void loadBranches() {
        repository.getActiveBranches(new BankDataRepository.CatalogCallback<BankDataRepository.BranchRecord>() {
            @Override
            public void onSuccess(List<BankDataRepository.BranchRecord> items) {
                if (isFinishing() || isDestroyed()) return;
                branches.clear();
                if (items != null) branches.addAll(items);

                if (branches.isEmpty()) {
                    setText(tvStatus, "Firestore chưa có dữ liệu chi nhánh.");
                    setText(tvBranchName, "Chưa có chi nhánh");
                    setText(tvBranchAddress, "Chưa cập nhật địa chỉ");
                    return;
                }

                recalculateDistancesAndSort();
                renderInteractiveMap(branches);
            }

            @Override
            public void onError(String message) {
                setText(tvStatus, "Không tải được dữ liệu chi nhánh.");
                Toast.makeText(CustomerBranchMapActivity.this, message, Toast.LENGTH_LONG).show();
            }
        });
    }

    private void recalculateDistancesAndSort() {
        if (branches.isEmpty()) return;

        Collections.sort(branches, Comparator.comparingDouble(b -> calculateDistanceMeters(userLat, userLng, b.latitude, b.longitude)));

        selectedBranch = branches.get(0);
        bindBranch(selectedBranch);
        filterAndRenderBranches(etSearch == null ? "" : etSearch.getText().toString());
    }

    private boolean isOpenNow(BankDataRepository.BranchRecord branch) {
        if (branch == null) return false;
        String hours = branch.openHours == null ? "" : branch.openHours.toLowerCase(Locale.ROOT);
        if (hours.contains("24/7") || hours.contains("24/24") || hours.contains("mở cửa 24/7")) {
            return true; // 24/7 ATMs are ALWAYS OPEN!
        }

        try {
            Calendar now = Calendar.getInstance();
            int hourNow = now.get(Calendar.HOUR_OF_DAY);
            int minNow = now.get(Calendar.MINUTE);
            int currentMinutes = hourNow * 60 + minNow;

            int openMinutes = 8 * 60; // 08:00
            int closeMinutes = 17 * 60; // 17:00

            return currentMinutes >= openMinutes && currentMinutes <= closeMinutes;
        } catch (Exception e) {
            return true;
        }
    }

    private void bindBranch(BankDataRepository.BranchRecord branch) {
        if (branch == null) return;
        selectedBranch = branch;

        setText(tvBranchName, branch.name);
        setText(tvBranchAddress, branch.address);
        setText(tvBranchHours, branch.openHours);
        setText(tvBranchPhone, branch.phone);

        double distMeters = calculateDistanceMeters(userLat, userLng, branch.latitude, branch.longitude);
        String distLong = formatDistanceLong(distMeters);

        boolean open = isOpenNow(branch);
        String statusLabel = open ? "Đang mở cửa • " : "Đã đóng cửa • ";

        TextView tvStatusText = findViewById(R.id.tv_branch_open_status);
        View statusContainer = findViewById(R.id.layout_branch_open_status_container);
        View statusDot = findViewById(R.id.dot_branch_open_status);

        if (tvStatusText != null) {
            tvStatusText.setText(statusLabel + (branch.openHours == null ? "08:00 - 17:00" : branch.openHours));
            if (open) {
                tvStatusText.setTextColor(android.graphics.Color.parseColor("#2E7D32"));
                if (statusDot != null) statusDot.setBackgroundResource(R.drawable.bg_dot_open_pulse);
                if (statusContainer != null) statusContainer.setBackgroundTintList(ColorStateList.valueOf(android.graphics.Color.parseColor("#E8F5E9")));
            } else {
                tvStatusText.setTextColor(android.graphics.Color.parseColor("#D32F2F"));
                if (statusDot != null) statusDot.setBackgroundResource(R.drawable.bg_dot_closed);
                if (statusContainer != null) statusContainer.setBackgroundTintList(ColorStateList.valueOf(android.graphics.Color.parseColor("#FFEBEE")));
            }
        }

        setText(findViewById(R.id.tv_branch_distance_long), distLong);
    }

    private void bindMapMarkers() {
        View markerUser = findViewById(R.id.map_marker_current_location);
        View markerSelected = findViewById(R.id.map_marker_selected_branch);
        View markerAtm1 = findViewById(R.id.map_marker_atm_1);
        View markerAtm2 = findViewById(R.id.map_marker_atm_2);
        View markerSecondary = findViewById(R.id.map_marker_secondary_branch);

        if (markerUser != null) {
            markerUser.setOnClickListener(v -> centerOnUserLocation());
        }
        if (markerSelected != null) {
            markerSelected.setOnClickListener(v -> {
                if (!branches.isEmpty()) bindBranch(branches.get(0));
            });
        }
        if (markerAtm1 != null) {
            markerAtm1.setOnClickListener(v -> {
                if (branches.size() > 1) bindBranch(branches.get(1));
            });
        }
        if (markerAtm2 != null) {
            markerAtm2.setOnClickListener(v -> {
                if (branches.size() > 2) bindBranch(branches.get(2));
            });
        }
        if (markerSecondary != null) {
            markerSecondary.setOnClickListener(v -> {
                if (branches.size() > 3) bindBranch(branches.get(3));
            });
        }
    }

    private void bindFilterChips() {
        View fAll = findViewById(R.id.btn_filter_all);
        View fBranch = findViewById(R.id.btn_filter_branch);
        View fAtm = findViewById(R.id.btn_filter_atm);
        View fOpen = findViewById(R.id.btn_filter_open_now);

        if (fAll != null) fAll.setOnClickListener(v -> {
            currentFilterType = "ALL";
            updateChipVisualStates("ALL");
            filterAndRenderBranches(etSearch == null ? "" : etSearch.getText().toString());
            Toast.makeText(this, "Hiển thị Tất cả Chi nhánh & ATM", Toast.LENGTH_SHORT).show();
        });

        if (fBranch != null) fBranch.setOnClickListener(v -> {
            currentFilterType = "BRANCH";
            updateChipVisualStates("BRANCH");
            filterAndRenderBranches(etSearch == null ? "" : etSearch.getText().toString());
            Toast.makeText(this, "Lọc danh sách Phòng Giao Dịch", Toast.LENGTH_SHORT).show();
        });

        if (fAtm != null) fAtm.setOnClickListener(v -> {
            currentFilterType = "ATM";
            updateChipVisualStates("ATM");
            filterAndRenderBranches(etSearch == null ? "" : etSearch.getText().toString());
            Toast.makeText(this, "Lọc danh sách Cây ATM 24/7", Toast.LENGTH_SHORT).show();
        });

        if (fOpen != null) fOpen.setOnClickListener(v -> {
            currentFilterType = "OPEN";
            updateChipVisualStates("OPEN");
            filterAndRenderBranches(etSearch == null ? "" : etSearch.getText().toString());
            Toast.makeText(this, "Lọc điểm Đang mở cửa", Toast.LENGTH_SHORT).show();
        });

        updateChipVisualStates("ALL");
    }

    private void updateChipVisualStates(String activeType) {
        setChipStyle(findViewById(R.id.btn_filter_all), "ALL".equals(activeType));
        setChipStyle(findViewById(R.id.btn_filter_branch), "BRANCH".equals(activeType));
        setChipStyle(findViewById(R.id.btn_filter_atm), "ATM".equals(activeType));
        setChipStyle(findViewById(R.id.btn_filter_open_now), "OPEN".equals(activeType));
    }

    private void setChipStyle(View view, boolean isActive) {
        if (!(view instanceof MaterialButton)) return;
        MaterialButton btn = (MaterialButton) view;
        int activeColor = getResources().getColor(R.color.tdt_brand_primary);
        int activeTextColor = getResources().getColor(R.color.tdt_on_primary);
        int inactiveColor = getResources().getColor(R.color.tdt_neutral_surface);
        int inactiveTextColor = getResources().getColor(R.color.tdt_text_primary);

        if (isActive) {
            btn.setBackgroundTintList(ColorStateList.valueOf(activeColor));
            btn.setTextColor(activeTextColor);
            btn.setIconTint(ColorStateList.valueOf(activeTextColor));
        } else {
            btn.setBackgroundTintList(ColorStateList.valueOf(inactiveColor));
            btn.setTextColor(inactiveTextColor);
            btn.setIconTint(ColorStateList.valueOf(activeColor));
        }
    }

    private void filterAndRenderBranches(String rawQuery) {
        String query = rawQuery == null ? "" : rawQuery.trim().toLowerCase(Locale.ROOT);
        List<BankDataRepository.BranchRecord> activeList = new ArrayList<>();

        for (BankDataRepository.BranchRecord branch : branches) {
            String value = (branch.name + " " + branch.address).toLowerCase(Locale.ROOT);
            boolean matchesSearch = query.isEmpty() || value.contains(query);
            boolean matchesFilter = true;

            if ("BRANCH".equals(currentFilterType)) {
                matchesFilter = value.contains("chi nhánh") || value.contains("phòng giao dịch") || value.contains("cn") || !value.contains("atm");
            } else if ("ATM".equals(currentFilterType)) {
                matchesFilter = value.contains("atm");
            } else if ("OPEN".equals(currentFilterType)) {
                matchesFilter = isOpenNow(branch);
            }

            if (matchesSearch && matchesFilter) {
                activeList.add(branch);
            }
        }

        if (!activeList.isEmpty()) {
            bindBranch(activeList.get(0));
        }

        if (tvStatus != null) {
            String locStatus = hasGpsLocation ? "Đã định vị GPS máy" : "Định vị vị trí Q.7, TP.HCM";
            tvStatus.setText(locStatus + " • Tìm thấy " + activeList.size() + "/" + branches.size() + " chi nhánh gần bạn.");
        }

        renderInteractiveMap(activeList);
    }

    private void showBranchList() {
        String query = etSearch == null ? "" : etSearch.getText().toString().trim().toLowerCase(Locale.ROOT);
        List<BankDataRepository.BranchRecord> filtered = new ArrayList<>();
        List<String> labels = new ArrayList<>();

        for (BankDataRepository.BranchRecord branch : branches) {
            String value = (branch.name + " " + branch.address).toLowerCase(Locale.ROOT);
            if (!query.isEmpty() && !value.contains(query)) continue;

            if ("BRANCH".equals(currentFilterType) && !(value.contains("chi nhánh") || value.contains("phòng giao dịch") || value.contains("cn") || !value.contains("atm"))) continue;
            if ("ATM".equals(currentFilterType) && !value.contains("atm")) continue;
            if ("OPEN".equals(currentFilterType) && !isOpenNow(branch)) continue;

            filtered.add(branch);

            double dist = calculateDistanceMeters(userLat, userLng, branch.latitude, branch.longitude);
            labels.add(branch.name + " (" + formatDistanceShort(dist) + ")\n📍 " + branch.address);
        }

        if (filtered.isEmpty()) {
            Toast.makeText(this, "Không có chi nhánh phù hợp.", Toast.LENGTH_SHORT).show();
            return;
        }

        String[] options = labels.toArray(new String[0]);
        new AlertDialog.Builder(this)
                .setTitle("Danh sách Chi nhánh & ATM (" + filtered.size() + ")")
                .setItems(options, (dialog, which) -> bindBranch(filtered.get(which)))
                .setNegativeButton("Đóng", null)
                .show();
    }

    private void centerOnUserLocation() {
        fetchGpsLocation();
        recalculateDistancesAndSort();
        if (mapWebView != null) {
            mapWebView.evaluateJavascript("if(window.map && window.featureGroup && window.featureGroup.getBounds().isValid()) { map.fitBounds(window.featureGroup.getBounds().pad(0.2)); } else if (window.map) { map.setView([" + userLat + "," + userLng + "], 13); }", null);
        }
        Toast.makeText(this, "Đã định vị về vị trí GPS của bạn!", Toast.LENGTH_SHORT).show();
    }

    private void bindActionButtons() {
        // Hotline Call button
        View tvPhone = findViewById(R.id.tv_branch_detail_phone);
        if (tvPhone != null) {
            tvPhone.setOnClickListener(v -> {
                if (selectedBranch != null && !TextUtils.isEmpty(selectedBranch.phone)) {
                    Intent dialIntent = new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + selectedBranch.phone.replaceAll("[^0-9]", "")));
                    startActivity(dialIntent);
                } else {
                    Intent dialIntent = new Intent(Intent.ACTION_DIAL, Uri.parse("tel:19006868"));
                    startActivity(dialIntent);
                }
            });
        }

        // Directions Google Maps button
        View btnDirections = findViewById(R.id.btn_branch_directions);
        if (btnDirections != null) {
            btnDirections.setOnClickListener(v -> {
                if (selectedBranch != null) {
                    double lat = selectedBranch.latitude != 0 ? selectedBranch.latitude : DEFAULT_LAT;
                    double lng = selectedBranch.longitude != 0 ? selectedBranch.longitude : DEFAULT_LNG;
                    Uri gmmIntentUri = Uri.parse("geo:" + lat + "," + lng + "?q=" + Uri.encode(selectedBranch.name + ", " + selectedBranch.address));
                    Intent mapIntent = new Intent(Intent.ACTION_VIEW, gmmIntentUri);
                    if (mapIntent.resolveActivity(getPackageManager()) != null) {
                        startActivity(mapIntent);
                    } else {
                        Intent browserMap = new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps/search/?api=1&query=" + lat + "," + lng));
                        startActivity(browserMap);
                    }
                }
            });
        }

        // Branch Detail Dialog button
        View btnDetail = findViewById(R.id.btn_branch_detail);
        if (btnDetail != null) {
            btnDetail.setOnClickListener(v -> showBranchDetailDialog());
        }
    }

    private void showBranchDetailDialog() {
        if (selectedBranch == null) return;

        double distMeters = calculateDistanceMeters(userLat, userLng, selectedBranch.latitude, selectedBranch.longitude);
        String details = "🏦 Tên chi nhánh: " + selectedBranch.name + "\n\n"
                + "📍 Địa chỉ: " + selectedBranch.address + "\n\n"
                + "📏 Khoảng cách: " + formatDistanceLong(distMeters) + "\n\n"
                + "⏰ Giờ mở cửa: " + (selectedBranch.openHours == null ? "08:00 - 17:00 (Thứ 2 - Thứ 6)" : selectedBranch.openHours) + "\n\n"
                + "📞 Hotline liên hệ: " + (selectedBranch.phone == null ? "1900 6868" : selectedBranch.phone) + "\n\n"
                + "🏧 Dịch vụ: Rút tiền ATM 24/7, Giao dịch quầy, Mở khoản vay, Tư vấn thẻ Sovereign VIP.";

        new AlertDialog.Builder(this)
                .setTitle("Chi tiết Chi nhánh TDT Bank")
                .setMessage(details)
                .setPositiveButton("GỌI HOTLINE", (dialog, which) -> {
                    Intent dialIntent = new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + (selectedBranch.phone != null ? selectedBranch.phone : "19006868")));
                    startActivity(dialIntent);
                })
                .setNeutralButton("CHỈ ĐƯỜNG MAPS", (dialog, which) -> {
                    Uri gmmIntentUri = Uri.parse("geo:" + selectedBranch.latitude + "," + selectedBranch.longitude + "?q=" + Uri.encode(selectedBranch.name));
                    Intent mapIntent = new Intent(Intent.ACTION_VIEW, gmmIntentUri);
                    startActivity(mapIntent);
                })
                .setNegativeButton("ĐÓNG", null)
                .show();
    }

    private double calculateDistanceMeters(double lat1, double lon1, double lat2, double lon2) {
        if (lat2 == 0 || lon2 == 0) return 500; // fallback 500m
        double R = 6371000; // Radius of Earth in meters
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return R * c;
    }

    private String formatDistanceShort(double meters) {
        if (meters < 1000) {
            return Math.round(meters) + " m";
        }
        return String.format(Locale.getDefault(), "%.1f km", meters / 1000.0);
    }

    private String formatDistanceLong(double meters) {
        if (meters < 1000) {
            return Math.round(meters) + " m từ vị trí của bạn";
        }
        return String.format(Locale.getDefault(), "%.1f km từ vị trí của bạn", meters / 1000.0);
    }

    private void setText(TextView view, String value) {
        if (view != null) view.setText(value == null || value.trim().isEmpty()
                ? "Chưa cập nhật" : value);
    }
}
