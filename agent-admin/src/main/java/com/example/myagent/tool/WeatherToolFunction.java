package com.example.myagent.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.Map;

/**
 * 实时天气查询工具（对照原项目 weather_query，调用 Open-Meteo 免费接口，无需 API Key）
 */
@Slf4j
@Component
public class WeatherToolFunction implements BaseTool {

    private final RestTemplate restTemplate = new RestTemplate();
    private final ObjectMapper objectMapper = new ObjectMapper();

    private static final Map<Integer, String> WEATHER_CODES = Map.ofEntries(
            Map.entry(0, "晴朗"), Map.entry(1, "主要晴朗"), Map.entry(2, "部分多云"),
            Map.entry(3, "阴天"), Map.entry(45, "雾"), Map.entry(48, "霾"),
            Map.entry(51, "小毛毛雨"), Map.entry(53, "中毛毛雨"), Map.entry(55, "大毛毛雨"),
            Map.entry(61, "小雨"), Map.entry(63, "中雨"), Map.entry(65, "大雨"),
            Map.entry(71, "小雪"), Map.entry(73, "中雪"), Map.entry(75, "大雪"),
            Map.entry(80, "小阵雨"), Map.entry(81, "中阵雨"), Map.entry(82, "大阵雨"),
            Map.entry(95, "雷阵雨"), Map.entry(96, "雷阵雨伴冰雹"), Map.entry(99, "强雷阵雨伴冰雹")
    );

    @Tool(name = "weather_query", description = "查询指定城市的当前实时天气，包括温度、体感温度、湿度、风速和天气状况描述")
    public String weatherQuery(String location) {
        log.info("[Tool调用] weather_query, location={}", location);
        if (location == null || location.isBlank()) {
            return "请输入有效的城市名称。";
        }
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.set("User-Agent", "Mozilla/5.0");
            HttpEntity<Void> entity = new HttpEntity<>(headers);

            String geoUrl = UriComponentsBuilder.fromHttpUrl("https://geocoding-api.open-meteo.com/v1/search")
                    .queryParam("name", location).queryParam("count", 1).queryParam("language", "zh")
                    .toUriString();
            ResponseEntity<String> geoResp = restTemplate.exchange(geoUrl, HttpMethod.GET, entity, String.class);
            JsonNode geo = objectMapper.readTree(geoResp.getBody());
            if (!geo.has("results") || geo.path("results").isEmpty()) {
                return "未找到城市 '" + location + "' 的地理位置信息。";
            }
            JsonNode city = geo.path("results").get(0);
            double lat = city.path("latitude").asDouble();
            double lon = city.path("longitude").asDouble();

            String weatherUrl = UriComponentsBuilder.fromHttpUrl("https://api.open-meteo.com/v1/forecast")
                    .queryParam("latitude", lat).queryParam("longitude", lon)
                    .queryParam("current", "temperature_2m,relative_humidity_2m,apparent_temperature,precipitation,weather_code,wind_speed_10m")
                    .queryParam("timezone", "auto")
                    .toUriString();
            ResponseEntity<String> weatherResp = restTemplate.exchange(weatherUrl, HttpMethod.GET, entity, String.class);
            JsonNode current = objectMapper.readTree(weatherResp.getBody()).path("current");
            if (current.isMissingNode()) {
                return "获取城市 '" + location + "' 天气数据失败。";
            }
            return String.format("城市: %s\n天气: %s\n当前温度: %.1f°C（体感 %.1f°C）\n湿度: %d%%\n风速: %.1f km/h\n时间: %s",
                    city.path("name").asText(),
                    WEATHER_CODES.getOrDefault(current.path("weather_code").asInt(), "未知"),
                    current.path("temperature_2m").asDouble(),
                    current.path("apparent_temperature").asDouble(),
                    current.path("relative_humidity_2m").asInt(),
                    current.path("wind_speed_10m").asDouble(),
                    current.path("time").asText());
        } catch (Exception e) {
            log.error("[Tool调用] weather_query 失败: {}", e.getMessage(), e);
            return "查询天气失败：" + e.getMessage();
        }
    }
}
