
package com.mediconnect.service;

import org.springframework.stereotype.Service;

@Service
public class MapsService {

    /**
     * Returns a Google Maps link for the given coordinates.
     * No API key is needed for simple coordinate links –
     * the key is only required for Maps Embed or Directions API calls.
     */
    public String link(double lat, double lng) {
        return "https://maps.google.com/?q=" + lat + "," + lng;
    }

    /**
     * Returns a Google Maps search link for a clinic address string.
     */
    public String linkByAddress(String address) {
        String encoded = address.replace(" ", "+");
        return "https://maps.google.com/?q=" + encoded;
    }
}
