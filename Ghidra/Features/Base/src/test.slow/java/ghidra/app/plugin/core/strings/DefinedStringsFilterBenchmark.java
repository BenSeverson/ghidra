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

import java.lang.reflect.Constructor;
import java.nio.charset.StandardCharsets;
import java.util.*;

import javax.swing.table.TableColumnModel;

import org.junit.Test;

import docking.widgets.filter.ContainsTextFilter;
import docking.widgets.table.*;
import ghidra.framework.plugintool.DummyPluginTool;
import ghidra.program.database.ProgramBuilder;
import ghidra.program.database.ProgramDB;
import ghidra.program.model.address.Address;
import ghidra.program.model.data.StringDataType;
import ghidra.program.model.listing.Listing;
import ghidra.program.model.mem.Memory;
import ghidra.program.util.ProgramLocation;
import ghidra.test.AbstractGhidraHeadedIntegrationTest;
import ghidra.util.table.GhidraTable;
import ghidra.util.task.TaskMonitor;

/**
 * Manual benchmark (not a regular test) for text filtering of the Defined Strings table.
 * <p>
 * System properties:
 * <ul>
 * <li>{@code bench.n}: number of strings (default 500000)</li>
 * <li>{@code bench.transformer}: {@code provider} (default) to use the row filter transformer
 * that the Defined Strings provider installs, or {@code default} to use the generic
 * {@link DefaultRowFilterTransformer}</li>
 * </ul>
 */
public class DefinedStringsFilterBenchmark extends AbstractGhidraHeadedIntegrationTest {

	private static final String[] WORDS = { "error", "warning", "file", "open", "close",
		"read", "write", "socket", "connect", "user", "password", "config", "init", "free",
		"alloc", "buffer", "overflow", "invalid", "parameter", "value", "string", "format" };

	@Test
	public void benchmarkFilter() throws Exception {
		int n = Integer.getInteger("bench.n", 500_000);

		long t0 = System.nanoTime();
		ProgramDB program = buildProgram(n);
		System.out.printf("BENCH built program with %d strings in %.1fs%n", n, secs(t0));

		DummyPluginTool tool = runSwing(() -> new DummyPluginTool());
		DefinedStringsTableModel model = runSwing(() -> new DefinedStringsTableModel(tool));
		// a real table, so that hidden columns are skipped by filtering as in the tool
		GhidraTable table = runSwing(() -> new GhidraTable(model));
		// apply the default hidden column state, as happens when the table is shown in the tool
		runSwing(() -> invokeInstanceMethod("setEventsEnabled", table.getColumnModel(),
			new Class<?>[] { boolean.class }, new Object[] { true }));
		t0 = System.nanoTime();
		runSwing(() -> model.reload(program));
		waitForTableModel(model);
		List<ProgramLocation> rows = new ArrayList<>(model.getUnfilteredData());
		System.out.printf("BENCH loaded %d rows in %.2fs%n", rows.size(), secs(t0));

		RowFilterTransformer<ProgramLocation> transformer =
			createTransformer(model, table.getColumnModel());
		GTableColumnModel columnModel = (GTableColumnModel) table.getColumnModel();
		for (int i = 0; i < model.getColumnCount(); i++) {
			if (columnModel.isVisible(i)) {
				System.out.println("BENCH visible column: " + model.getColumnName(i));
			}
		}

		// simulate a user typing, then editing, a filter; each change is a full refilter
		String[] filterTexts = { "pass", "password", "pa", "overflow", "zzz", "overflow" };

		// 1) the raw cost of evaluating the filter on every row
		for (String text : filterTexts) {
			TableTextFilter<ProgramLocation> filter =
				new TableTextFilter<>(new ContainsTextFilter(text, false, true), transformer);
			t0 = System.nanoTime();
			int matches = 0;
			for (ProgramLocation row : rows) {
				if (filter.acceptsRow(row)) {
					matches++;
				}
			}
			System.out.printf("BENCH loop filter '%s': %d matches in %.2fs%n", text, matches,
				secs(t0));
		}

		// 2) end to end, through the threaded table model, as when typing in the filter field
		for (String text : filterTexts) {
			TableTextFilter<ProgramLocation> filter =
				new TableTextFilter<>(new ContainsTextFilter(text, false, true), transformer);
			t0 = System.nanoTime();
			runSwing(() -> model.setTableFilter(filter));
			waitForTableModel(model);
			System.out.printf("BENCH table filter '%s': %d rows in %.2fs%n", text,
				model.getRowCount(), secs(t0));
		}

		System.gc();
		Runtime rt = Runtime.getRuntime();
		System.out.printf("BENCH heap used after filtering: %d MB%n",
			(rt.totalMemory() - rt.freeMemory()) / (1024 * 1024));

		runSwing(() -> {
			table.dispose();
			model.dispose();
			tool.close();
		});
		program.release(this);
	}

	@SuppressWarnings("unchecked")
	private RowFilterTransformer<ProgramLocation> createTransformer(
			DefinedStringsTableModel model, TableColumnModel columnModel) throws Exception {
		String type = System.getProperty("bench.transformer", "provider");
		System.out.println("BENCH transformer: " + type);
		if (type.equals("default")) {
			return new DefaultRowFilterTransformer<>(model, columnModel);
		}
		// reflection, so that this benchmark also compiles against code without this class
		Class<?> clazz = Class.forName(getClass().getPackageName() +
			".DefinedStringsRowFilterTransformer");
		Constructor<?> c =
			clazz.getDeclaredConstructor(DefinedStringsTableModel.class, TableColumnModel.class);
		c.setAccessible(true);
		return (RowFilterTransformer<ProgramLocation>) c.newInstance(model, columnModel);
	}

	private ProgramDB buildProgram(int n) throws Exception {
		ProgramBuilder builder = new ProgramBuilder("strings", ProgramBuilder._TOY, this);
		ProgramDB program = builder.getProgram();
		Random random = new Random(12345);

		List<byte[]> strings = new ArrayList<>(n);
		long totalSize = 0;
		for (int i = 0; i < n; i++) {
			StringBuilder sb = new StringBuilder();
			int words = 2 + random.nextInt(4);
			for (int w = 0; w < words; w++) {
				if (w > 0) {
					sb.append(random.nextBoolean() ? ' ' : '_');
				}
				sb.append(WORDS[random.nextInt(WORDS.length)]);
			}
			sb.append(' ').append(i);
			byte[] bytes = (sb.toString() + "\0").getBytes(StandardCharsets.US_ASCII);
			strings.add(bytes);
			totalSize += bytes.length;
		}

		int tx = program.startTransaction("build");
		try {
			Memory memory = program.getMemory();
			Address start = program.getAddressFactory().getDefaultAddressSpace().getAddress(0x100000);
			memory.createInitializedBlock(".rodata", start, totalSize, (byte) 0,
				TaskMonitor.DUMMY, false);
			Listing listing = program.getListing();
			Address addr = start;
			for (byte[] bytes : strings) {
				memory.setBytes(addr, bytes);
				listing.createData(addr, StringDataType.dataType, bytes.length);
				addr = addr.add(bytes.length);
			}
		}
		finally {
			program.endTransaction(tx, true);
		}
		return program;
	}

	private static double secs(long startNanos) {
		return (System.nanoTime() - startNanos) / 1e9;
	}
}
