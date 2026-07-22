package com.realworld.realback.tiles;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
public class RealTilesController {

    private final RealTilesService realTilesService;

    public RealTilesController(RealTilesService realTilesService) {
        this.realTilesService = realTilesService;
    }

    @GetMapping("/real_tiles")
    public RealTilesResponse getRealTiles(
            @RequestParam double x,
            @RequestParam double z,
            @RequestParam(required = false) Double heading,
            @RequestParam(required = false) String direction,
            @RequestParam(defaultValue = "1") @Min(0) @Max(2) int lookahead
    ) {
        return realTilesService.getTilesAround(x, z, heading, direction, lookahead);
    }
}
