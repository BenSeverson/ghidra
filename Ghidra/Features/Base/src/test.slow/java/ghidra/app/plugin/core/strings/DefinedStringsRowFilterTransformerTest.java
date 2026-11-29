/* ###
 * IP: GHIDRA
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package ghidra.app.plugin.core.strings;

import static org.junit.Assert.*;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import org.junit.*;

import docking.widgets.table.DefaultRowFilterTransformer;
import ghidra.framework.plugintool.DummyPluginTool;
import ghidra.program.database.ProgramBuilder;
import ghidra.program.database.ProgramDB;
import ghidra.program.model.address.Address;
import ghidra.program.model.data.*;
import ghidra.program.model.listing.Data;
import ghidra.program.util.ProgramLocation;
import ghidra.test.AbstractGhidraHeadedIntegrationTest;

public class DefinedStringsRowFilterTransformerTest extends AbstractGhidraHeadedIntegrationTest {

	private ProgramBuilder builder;
	private ProgramDB program;
	private DummyPluginTool tool;
	private DefinedStringsTableModel model;

	@Before
	public void setUp() throws Exception {
		builder = new ProgramBuilder("strings", ProgramBuilder._TOY, this);
		builder.createMemory(".rodata", "0x1000", 0x100);
		createString("0x1000", "hello world");
		createString("0x1010", "<html><b>bold</b>");
		builder.createString("0x1030", "unicode", StandardCharsets.UTF_16BE, true,
			UnicodeDataType.dataType);
		builder.createString("0x1050", "char array", StandardCharsets.US_ASCII, true,
			new ArrayDataType(CharDataType.dataType, 11, 1));
		program = builder.getProgram();

		tool = runSwing(() -> new DummyPluginTool());
		model = runSwing(() -> new DefinedStringsTableModel(tool));
		runSwing(() -> model.reload(program));
		waitForTableModel(model);
		assertEquals(4, model.getRowCount());
	}

	@After
	public void tearDown() {
		runSwing(() -> {
			model.dispose();
			tool.close();
		});
		builder.dispose();
	}

	@Test
	public void testCachedFilterStringsMatchDefault() {
		// with no column model, every column is used for filtering
		DefaultRowFilterTransformer<ProgramLocation> expected =
			new DefaultRowFilterTransformer<>(model, null);
		DefinedStringsRowFilterTransformer actual =
			new DefinedStringsRowFilterTransformer(model, null);

		for (ProgramLocation row : model.getModelData()) {
			assertEquals("filter strings for " + row, new ArrayList<>(expected.transform(row)),
				new ArrayList<>(actual.transform(row)));
		}
	}

	@Test
	public void testCacheIsRefreshedWhenProgramChanges() throws Exception {
		DefinedStringsRowFilterTransformer transformer =
			new DefinedStringsRowFilterTransformer(model, null);
		ProgramLocation row = model.findEquivProgramLocation(new ProgramLocation(program,
			addr("0x1000")));
		assertTrue(transformer.transform(row).contains("hello world"));

		tx(program, () -> program.getMemory().setBytes(addr("0x1000"), "jello".getBytes()));

		List<String> strings = transformer.transform(row);
		assertTrue(strings.toString(), strings.contains("jello world"));
		assertFalse(strings.toString(), strings.contains("hello world"));
	}

	@Test
	public void testCacheIsRefreshedWhenSettingsChange() throws Exception {
		int repColumn = DefinedStringsTableModel.COLUMNS.STRING_REP_COL.ordinal();
		ProgramLocation row = model.findEquivProgramLocation(new ProgramLocation(program,
			addr("0x1000")));
		Data data = program.getListing().getDataAt(addr("0x1000"));
		assertEquals("\"hello world\"", model.getCachedFilterString(row, repColumn));

		tx(program, () -> {
			TranslationSettingsDefinition.TRANSLATION.setTranslatedValue(data, "translated");
			TranslationSettingsDefinition.TRANSLATION.setShowTranslated(data, true);
		});

		String rep = model.getCachedFilterString(row, repColumn);
		assertTrue(rep, rep.contains("translated"));
	}

	private void createString(String address, String s) throws Exception {
		builder.createString(address, s, StandardCharsets.US_ASCII, true,
			StringDataType.dataType);
	}

	private Address addr(String s) {
		return program.getAddressFactory().getAddress(s);
	}
}
