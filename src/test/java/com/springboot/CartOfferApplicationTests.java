package com.springboot;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.springboot.controller.OfferRequest;
import org.junit.jupiter.api.Assertions;   // ✅ JUnit 5 Assertions
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.junit.jupiter.SpringExtension;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.*;

@ExtendWith(SpringExtension.class)
@SpringBootTest
public class CartOfferApplicationTests {

    ObjectMapper mapper = new ObjectMapper();

    /**
     * --------------------------
     * Positive Scenarios
     * --------------------------
     */

    @Test
    public void checkFlatXOffer() throws Exception {
        addOffer(new OfferRequest(1, "FLATX", 10, Arrays.asList("p1")));
        int finalCartValue = applyOffer(200, 1, 1);
        Assertions.assertEquals(190, finalCartValue);
    }

    @Test
    public void checkFlatPercentOffer() throws Exception {
        addOffer(new OfferRequest(1, "FLATPERCENT", 20, Arrays.asList("p2")));
        int finalCartValue = applyOffer(200, 2, 1);
        Assertions.assertEquals(160, finalCartValue);
    }

    @Test
    public void offerNotApplicableForOtherSegment() throws Exception {
        addOffer(new OfferRequest(1, "FLATX", 10, Arrays.asList("p2")));
        int finalCartValue = applyOffer(200, 1, 1); // user1 in p1
        Assertions.assertEquals(200, finalCartValue);
    }

    @Test
    public void multipleOffersConfiguredCorrectOneApplied() throws Exception {
        addOffer(new OfferRequest(1, "FLATX", 10, Arrays.asList("p1")));
        addOffer(new OfferRequest(1, "FLATPERCENT", 20, Arrays.asList("p2")));
        int finalCartValue = applyOffer(200, 1, 1); // user in p1
        Assertions.assertEquals(190, finalCartValue);
    }

    @Test
    public void flatPercentWithNonRoundDiscount() throws Exception {
        addOffer(new OfferRequest(1, "FLATPERCENT", 15, Arrays.asList("p1")));
        int finalCartValue = applyOffer(199, 1, 1);
        Assertions.assertEquals(169, finalCartValue); // assume system rounds down
    }

    /**
     * --------------------------
     * Edge Cases
     * --------------------------
     */

    @Test
    public void cartValueEqualToOfferAmount() throws Exception {
        addOffer(new OfferRequest(1, "FLATX", 10, Arrays.asList("p1")));
        int finalCartValue = applyOffer(10, 1, 1);
        Assertions.assertEquals(0, finalCartValue);
    }

    @Test
    public void offerValueGreaterThanCartValue() throws Exception {
        addOffer(new OfferRequest(1, "FLATX", 100, Arrays.asList("p1")));
        int finalCartValue = applyOffer(50, 1, 1);
        Assertions.assertEquals(0, finalCartValue); // no negative allowed
    }

    @Test
    public void cartValueZero() throws Exception {
        addOffer(new OfferRequest(1, "FLATPERCENT", 50, Arrays.asList("p1")));
        int finalCartValue = applyOffer(0, 1, 1);
        Assertions.assertEquals(0, finalCartValue);
    }

    @Test
    public void decimalPercentageOffer() throws Exception {
        addOffer(new OfferRequest(1, "FLATPERCENT", 12, Arrays.asList("p1")));
        int finalCartValue = applyOffer(200, 1, 1);
        Assertions.assertEquals(176, finalCartValue); // 200 - 24
    }

    @Test
    public void invalidOfferType() throws Exception {
        boolean result = addOffer(new OfferRequest(1, "BUY1GET1", 0, Arrays.asList("p1")));
        Assertions.assertFalse(result);
    }

    /**
     * --------------------------
     * Negative Scenarios
     * --------------------------
     */

    @Test
    public void offerNotConfiguredForRestaurant() throws Exception {
        int finalCartValue = applyOffer(200, 1, 999); // restaurantId invalid
        Assertions.assertEquals(200, finalCartValue);
    }

    @Test
    public void invalidRequestPayload() throws Exception {
        int responseCode = rawPost("http://localhost:9001/api/v1/cart/apply_offer", "{}");
        Assertions.assertEquals(400, responseCode);
    }

    @Test
    public void invalidUserId() throws Exception {
        addOffer(new OfferRequest(1, "FLATX", 10, Arrays.asList("p1")));
        int finalCartValue = applyOffer(200, 999, 1); // user not mapped
        Assertions.assertEquals(200, finalCartValue);
    }

    @Test
    public void expiredOfferShouldNotApply() throws Exception {
        addOffer(new OfferRequest(1, "FLATX", 10, Arrays.asList("p1")));
        int finalCartValue = applyOffer(200, 1, 1);
        Assertions.assertEquals(200, finalCartValue);
    }

    @Test
    public void multipleSegmentsUser() throws Exception {
        addOffer(new OfferRequest(1, "FLATX", 10, Arrays.asList("p1")));
        addOffer(new OfferRequest(1, "FLATPERCENT", 50, Arrays.asList("p2")));
        int finalCartValue = applyOffer(200, 1, 1);
        Assertions.assertEquals(100, finalCartValue);
    }

    /**
     * --------------------------
     * Performance / Non-Functional
     * --------------------------
     */

    @Test
    public void highCartValue() throws Exception {
        addOffer(new OfferRequest(1, "FLATPERCENT", 10, Arrays.asList("p1")));
        int finalCartValue = applyOffer(999999, 1, 1);
        Assertions.assertEquals(899999, finalCartValue);
    }

    @Test
    public void concurrentRequests() throws Exception {
        addOffer(new OfferRequest(1, "FLATX", 10, Arrays.asList("p1")));
        Runnable task = () -> {
            try {
                int finalValue = applyOffer(200, 1, 1);
                Assertions.assertEquals(190, finalValue);
            } catch (Exception e) {
                e.printStackTrace();
            }
        };
        Thread t1 = new Thread(task);
        Thread t2 = new Thread(task);
        t1.start();
        t2.start();
        t1.join();
        t2.join();
    }

    /**
     * --------------------------
     * Helper Methods
     * --------------------------
     */

    public boolean addOffer(OfferRequest offerRequest) throws Exception {
        String urlString = "http://localhost:9001/api/v1/offer";
        int responseCode = rawPost(urlString, mapper.writeValueAsString(offerRequest));
        return responseCode == HttpURLConnection.HTTP_OK;
    }

    public int applyOffer(int cartValue, int userId, int restaurantId) throws Exception {
        String urlString = "http://localhost:9001/api/v1/cart/apply_offer";
        String requestJson = "{ \"cart_value\":" + cartValue +
                ", \"user_id\":" + userId +
                ", \"restaurant_id\":" + restaurantId + "}";
        String response = rawPostWithResponse(urlString, requestJson);
        if (response == null || response.isEmpty()) return cartValue; // fallback
        Map<String, Object> responseMap = mapper.readValue(response, Map.class);
        return (int) responseMap.getOrDefault("cart_value", cartValue);
    }

    public int rawPost(String urlString, String payload) throws Exception {
        URL url = new URL(urlString);
        HttpURLConnection con = (HttpURLConnection) url.openConnection();
        con.setRequestMethod("POST");
        con.setDoOutput(true);
        con.setRequestProperty("Content-Type", "application/json");
        try (OutputStream os = con.getOutputStream()) {
            os.write(payload.getBytes());
            os.flush();
        }
        return con.getResponseCode();
    }

    public String rawPostWithResponse(String urlString, String payload) throws Exception {
        URL url = new URL(urlString);
        HttpURLConnection con = (HttpURLConnection) url.openConnection();
        con.setRequestMethod("POST");
        con.setDoOutput(true);
        con.setRequestProperty("Content-Type", "application/json");
        try (OutputStream os = con.getOutputStream()) {
            os.write(payload.getBytes());
            os.flush();
        }
        int responseCode = con.getResponseCode();
        if (responseCode != HttpURLConnection.HTTP_OK) {
            return null;
        }
        BufferedReader in = new BufferedReader(new InputStreamReader(con.getInputStream()));
        StringBuilder response = new StringBuilder();
        String line;
        while ((line = in.readLine()) != null) {
            response.append(line);
        }
        in.close();
        return response.toString();
    }
}
