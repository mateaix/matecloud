package vip.mate.system.admin.application.model;

import org.junit.jupiter.api.Test;
import vip.mate.base.channel.FieldSpec;

import java.net.URI;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModelProviderDescriptorsAimlApiTest {

    @Test
    void aimlApiVendorIsRegisteredAsLlmWithOfficialBaseUrl() {
        ModelProviderDescriptors.VendorSpec spec = ModelProviderDescriptors.get("aimlapi");
        assertNotNull(spec, "AIMLAPI vendor must be registered");
        assertEquals(ModelVendor.AIMLAPI, spec.vendor());
        assertEquals(List.of(ModelType.LLM), spec.modalities());
        assertEquals("AI/ML API", spec.descriptor().getName());

        List<FieldSpec> fields = spec.descriptor().getFields();
        FieldSpec apiKey = fields.stream().filter(f -> f.key().equals("apiKey")).findFirst().orElseThrow();
        assertTrue(apiKey.secret());
        assertTrue(apiKey.required());

        FieldSpec baseUrl = fields.stream().filter(f -> f.key().equals("baseUrl")).findFirst().orElseThrow();
        URI uri = URI.create(baseUrl.placeholder());
        assertEquals("https", uri.getScheme());
        assertEquals("api.aimlapi.com", uri.getHost());
        assertEquals("/v1", uri.getPath());
    }
}
