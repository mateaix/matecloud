package vip.mate.api.authz.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WriteTuplesResponse implements Serializable {
    private static final long serialVersionUID = 1L;

    private long revision;
    private String zookie;
}
