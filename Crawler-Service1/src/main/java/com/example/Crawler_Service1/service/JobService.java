package com.example.Crawler_Service1.service;

import com.example.Crawler_Service1.entity.Jobs;
import com.example.Crawler_Service1.repository.JobsRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;
import java.util.ArrayList;
import java.util.List;

@Service
public class JobService {

    private static final Logger logger = LoggerFactory.getLogger(JobService.class);

    private static final String REMOTEOK_URL = "https://remoteok.com/api";
    private static final String ARBEITNOW_URL = "https://www.arbeitnow.com/api/job-board-api";
    private static final String ADZUNA_COUNTRY = "in";
    private static final String ADZUNA_APP_ID = "72b713aa";
    private static final String ADZUNA_APP_KEY = "a20e86c19a5a03c1c8bea22aa07c3a2c";

    @Autowired
    private RestTemplate restTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JobsRepository jobsRepository;

    public void fetchAndStoreAllJobs() {
        List<Jobs> jobs = new ArrayList<>();
        jobs.addAll(fetchFromRemoteOk());
        jobs.addAll(fetchFromArbeitnow());
        jobs.addAll(fetchFromAdzuna());

        logger.info("Saving {} jobs to database.", jobs.size());
        jobsRepository.saveAll(jobs);
    }

    public List<Jobs> getAllJobsFromDb() {
        return jobsRepository.findAllJobs();
    }

    public List<Jobs> getJobsByKeyword(String keyword) {
        return jobsRepository.findByPositionContainingIgnoreCase(keyword);
    }

    private List<Jobs> fetchFromRemoteOk(){
        List<Jobs> results=new ArrayList<>();
        try{
            /**
             * Calls RemoteOk’s API to get job data in JSON format.
             * Parses the JSON response using ObjectMapper.
             */
            String url="https://remoteok.com/api";
            String json=restTemplate.getForObject(url, String.class);
            JsonNode root=objectMapper.readTree(json);

            /**
             * Skips index 0 (since RemoteOk sometimes sends metadata at index 0).
             * Loops through each job node in the JSON
             */
            for (int i = 1; i < root.size(); i++) {
                JsonNode node = root.get(i);

                /**
                 * Creates a new Jobs object for each job found in the JSON.
                 * Maps JSON fields to your entity fields.
                 * Calls parseTags() to handle the tags as a comma-separated string.
                 */
                Jobs job = Jobs.builder()
                        .id("remoteok-" + node.path("id").asText())
                        .site("RemoteOk")
                        .position(node.path("position").asText())
                        .company(node.path("company").asText())
                        .location(node.path("location").asText())
                        .url(node.path("url").asText())
                        .date(node.path("date").asText())
                        .tags(parseTags(node))
                        .build();

                /**
                 * Adds each job to the results list.
                 */
                results.add(job);
            }
            /**
             * Logs the number of jobs fetched.
             * Catches and logs any errors during fetching/parsing.
             * Returns the list of jobs.
             */
            logger.info("Fetched {} jobs from RemoteOk", results.size());
        } catch (Exception e) {
            logger.error("Error fetching from RemoteOK: {}", e.getMessage());
        }
        return results;

    }


    private List<Jobs> fetchFromArbeitnow() {
        List<Jobs> results = new ArrayList<>();

        try {
            String json = restTemplate.getForObject(ARBEITNOW_URL, String.class);
            ArrayNode jobsArray = (ArrayNode) objectMapper.readTree(json).path("data");

            for (JsonNode node : jobsArray) {
                Jobs job = Jobs.builder()
                        .id("arbeitnow-" + node.path("slug").asText())
                        .site("Arbeitnow")
                        .position(node.path("title").asText())
                        .company(node.path("company_name").asText())
                        .location(node.path("location").asText())
                        .url(node.path("url").asText())
                        .date("")  // Not provided
                        .tags("")  // Not provided
                        .build();

                results.add(job);
            }

            logger.info("Fetched {} jobs from Arbeitnow", results.size());
        } catch (Exception e) {
            logger.error("Error fetching from Arbeitnow", e);
        }

        return results;
    }

    private List<Jobs> fetchFromAdzuna() {
        List<Jobs> results = new ArrayList<>();

        try {
            String url = String.format(
                    "https://api.adzuna.com/v1/api/jobs/%s/search/1?app_id=%s&app_key=%s&results_per_page=20&content-type=application/json",
                    ADZUNA_COUNTRY, ADZUNA_APP_ID, ADZUNA_APP_KEY
            );

            String json = restTemplate.getForObject(url, String.class);
            ArrayNode jobsArray = (ArrayNode) objectMapper.readTree(json).path("results");

            for (JsonNode node : jobsArray) {
                Jobs job = Jobs.builder()
                        .id("adzuna-" + node.path("id").asText())
                        .site("Adzuna")
                        .position(node.path("title").asText())
                        .company(node.path("company").path("display_name").asText())
                        .location(node.path("location").path("display_name").asText())
                        .url(node.path("redirect_url").asText())
                        .date(node.path("created").asText())
                        .tags("")  // Tags not provided
                        .build();

                results.add(job);
            }

            logger.info("Fetched {} jobs from Adzuna", results.size());
        } catch (Exception e) {
            logger.error("Error fetching from Adzuna", e);
        }

        return results;
    }

    private String parseTags(JsonNode node) {
        try {
            ArrayNode tagsNode = (ArrayNode) node.path("tags");
            if (tagsNode != null && tagsNode.isArray() && tagsNode.size() > 0) {
                return String.join(",", objectMapper.convertValue(tagsNode, List.class));
            }
        } catch (Exception e) {
            logger.warn("Failed to parse tags", e);
        }
        return "";
    }
}
