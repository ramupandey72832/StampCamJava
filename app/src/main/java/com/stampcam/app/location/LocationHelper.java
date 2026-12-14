package com.stampcam.app.location;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;

import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class LocationHelper {

    public interface OnLocationChangedCallback {
        void onLocationUpdated(String formattedGps, String formattedAddress);
    }

    private final Context context;
    private final LocationManager locationManager;
    private final ExecutorService geocodeExecutor = Executors.newSingleThreadExecutor();

    private volatile String currentGpsText = "GPS: Acquiring...";
    private volatile String currentAddressText = "";
    private volatile Location lastLocation = null;
    private double lastGeocodedLat = Double.NaN;
    private double lastGeocodedLon = Double.NaN;
    private OnLocationChangedCallback callback;

    private final LocationListener locationListener = new LocationListener() {
        @Override
        public void onLocationChanged(@NonNull Location location) {
            handleNewLocation(location);
        }

        @Override
        public void onStatusChanged(String provider, int status, Bundle extras) {
        }

        @Override
        public void onProviderEnabled(@NonNull String provider) {
        }

        @Override
        public void onProviderDisabled(@NonNull String provider) {
        }
    };

    public LocationHelper(Context context) {
        this.context = context.getApplicationContext();
        this.locationManager = (LocationManager) this.context.getSystemService(Context.LOCATION_SERVICE);
    }

    public void setCallback(OnLocationChangedCallback callback) {
        this.callback = callback;
    }

    public String getCurrentGpsText() {
        return currentGpsText;
    }

    public String getCurrentAddressText() {
        return currentAddressText;
    }

    public Location getLastLocation() {
        return lastLocation;
    }

    public boolean hasLocationPermission() {
        return ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED
                || ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    public void startUpdates() {
        if (!hasLocationPermission() || locationManager == null) {
            currentGpsText = "GPS: Permission required";
            notifyCallback();
            return;
        }

        try {
            Location bestLastKnown = null;
            if (locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                bestLastKnown = locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER);
                locationManager.requestLocationUpdates(
                        LocationManager.GPS_PROVIDER, 2000L, 2f, locationListener, Looper.getMainLooper());
            }
            if (locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                Location netLoc = locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER);
                if (bestLastKnown == null || (netLoc != null && netLoc.getTime() > bestLastKnown.getTime())) {
                    bestLastKnown = netLoc;
                }
                locationManager.requestLocationUpdates(
                        LocationManager.NETWORK_PROVIDER, 3000L, 5f, locationListener, Looper.getMainLooper());
            }

            if (bestLastKnown != null) {
                handleNewLocation(bestLastKnown);
            } else if (!locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)
                    && !locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                currentGpsText = "GPS: Disabled";
                notifyCallback();
            }
        } catch (SecurityException ignored) {
            currentGpsText = "GPS: Permission denied";
            notifyCallback();
        }
    }

    public void stopUpdates() {
        if (locationManager != null) {
            try {
                locationManager.removeUpdates(locationListener);
            } catch (SecurityException ignored) {
            }
        }
    }

    public void shutdown() {
        stopUpdates();
        geocodeExecutor.shutdownNow();
    }

    private void handleNewLocation(Location location) {
        this.lastLocation = location;
        double lat = location.getLatitude();
        double lon = location.getLongitude();

        String latDir = lat >= 0 ? "N" : "S";
        String lonDir = lon >= 0 ? "E" : "W";
        currentGpsText = String.format(Locale.US, "%.5f° %s, %.5f° %s",
                Math.abs(lat), latDir, Math.abs(lon), lonDir);

        notifyCallback();

        boolean movedEnough = Double.isNaN(lastGeocodedLat)
                || Math.abs(lat - lastGeocodedLat) > 0.0005
                || Math.abs(lon - lastGeocodedLon) > 0.0005;

        if (movedEnough && Geocoder.isPresent()) {
            lastGeocodedLat = lat;
            lastGeocodedLon = lon;
            geocodeExecutor.execute(() -> resolveAddress(lat, lon));
        }
    }

    @SuppressWarnings("deprecation")
    private void resolveAddress(double lat, double lon) {
        try {
            Geocoder geocoder = new Geocoder(context, Locale.getDefault());
            List<Address> addresses = geocoder.getFromLocation(lat, lon, 1);
            if (addresses != null && !addresses.isEmpty()) {
                Address addr = addresses.get(0);
                StringBuilder sb = new StringBuilder();
                if (addr.getSubLocality() != null) {
                    sb.append(addr.getSubLocality());
                } else if (addr.getThoroughfare() != null) {
                    sb.append(addr.getThoroughfare());
                }
                if (addr.getLocality() != null) {
                    if (sb.length() > 0) sb.append(", ");
                    sb.append(addr.getLocality());
                }
                if (addr.getAdminArea() != null) {
                    if (sb.length() > 0) sb.append(", ");
                    sb.append(addr.getAdminArea());
                }
                if (addr.getCountryCode() != null) {
                    if (sb.length() > 0) sb.append(" ");
                    sb.append(addr.getCountryCode());
                }
                currentAddressText = sb.toString().trim();
                notifyCallback();
            }
        } catch (IOException | IllegalArgumentException ignored) {
        }
    }

    private void notifyCallback() {
        if (callback != null) {
            callback.onLocationUpdated(currentGpsText, currentAddressText);
        }
    }
}
