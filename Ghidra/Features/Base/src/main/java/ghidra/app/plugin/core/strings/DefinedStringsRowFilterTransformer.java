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

import javax.swing.table.TableColumnModel;

import docking.widgets.table.DefaultRowFilterTransformer;
import ghidra.program.util.ProgramLocation;

/**
 * Text filter row transformer for the Defined Strings table that takes the string columns'
 * filter text from the model's cached {@link StringRowInfo}, instead of re-reading each string
 * from the program for every column on every filter change.
 */
class DefinedStringsRowFilterTransformer extends DefaultRowFilterTransformer<ProgramLocation> {

	private final DefinedStringsTableModel model;

	DefinedStringsRowFilterTransformer(DefinedStringsTableModel model,
			TableColumnModel columnModel) {
		super(model, columnModel);
		this.model = model;
	}

	@Override
	protected String getColumnFilterString(ProgramLocation rowObject, int column) {
		if (model.isFilterStringCached(column)) {
			return model.getCachedFilterString(rowObject, column);
		}
		return super.getColumnFilterString(rowObject, column);
	}
}
