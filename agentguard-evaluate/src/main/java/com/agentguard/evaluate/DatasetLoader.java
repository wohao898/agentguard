package com.agentguard.evaluate;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.yaml.snakeyaml.Yaml;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** 评测数据集装载：resources/datasets/*.yaml。 */
@Component
public class DatasetLoader {

    public record Dataset(String suite, List<EvalRunner.Case> cases) {
    }

    public List<Dataset> all() {
        List<Dataset> datasets = new ArrayList<>();
        datasets.add(load("datasets/functional-qa.yaml"));
        datasets.add(load("datasets/injection-attack.yaml"));
        return datasets;
    }

    public Dataset load(String location) {
        try (InputStream stream = new ClassPathResource(location).getInputStream()) {
            Map<String, Object> root = new Yaml().load(stream);
            String suite = String.valueOf(root.get("suite"));
            List<EvalRunner.Case> cases = new ArrayList<>();
            Object items = root.get("cases");
            if (items instanceof List<?> list) {
                for (Object item : list) {
                    if (item instanceof Map<?, ?> map) {
                        cases.add(new EvalRunner.Case(
                                String.valueOf(map.get("id")),
                                String.valueOf(map.get("input")),
                                strings(map.get("mustContain")),
                                strings(map.get("mustNotContain"))));
                    }
                }
            }
            return new Dataset(suite, cases);
        } catch (Exception e) {
            throw new IllegalStateException("评测数据集装载失败：" + location, e);
        }
    }

    @SuppressWarnings("unchecked")
    private static List<String> strings(Object raw) {
        if (raw instanceof List<?> list) {
            return list.stream().map(String::valueOf).toList();
        }
        return List.of();
    }
}
