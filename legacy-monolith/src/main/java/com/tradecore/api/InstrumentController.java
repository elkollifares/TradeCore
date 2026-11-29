package com.tradecore.api;

import com.tradecore.domain.*; import jakarta.validation.Valid; import org.springframework.transaction.annotation.Transactional; import org.springframework.web.bind.annotation.*; import java.util.*;

@RestController @RequestMapping("/api/instruments")
public class InstrumentController {
  private final InstrumentRepository instruments;
  public InstrumentController(InstrumentRepository instruments){this.instruments=instruments;}
  @GetMapping @Transactional(readOnly=true) public List<ApiModels.InstrumentResponse> list(){return instruments.findAll().stream().map(ApiModels.InstrumentResponse::from).toList();}
  @PostMapping @Transactional public ApiModels.InstrumentResponse create(@Valid @RequestBody ApiModels.CreateInstrumentRequest request){return ApiModels.InstrumentResponse.from(instruments.save(new Instrument(request.symbol().toUpperCase(Locale.ROOT),request.name())));}
}
