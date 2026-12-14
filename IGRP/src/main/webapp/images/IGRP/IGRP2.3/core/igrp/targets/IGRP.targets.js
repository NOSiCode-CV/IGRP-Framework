let mWindow = null,
	mUrl = null;

(function($){
	if($ && $.IGRP && !$.IGRP.targets){


		//submit page
		const submit = function(p){

			p = p || {};

			$.IGRP.utils.clearSubmittables();

			try{

				const sform = $.IGRP.utils.getForm(),

					fields = $.IGRP.utils.getFieldsValidate(sform);
				let //$('input[required],select[required],textarea[required]',form).not('.no-validation'),

					validate = p.validate !== false;
				const action = $.IGRP.utils.getSubmitParams(p.url, p.form, p.scrollTo);

				fields.addClass('submittable');

				if(p.clicked && p.clicked[0]){

					if(p.clicked.parents('li.operationTable')[0]){
						validate = false;
					}
					else if(!p.clicked.is('[notvalidatefields]') || ( p.clicked.is('[notvalidatefields]') && p.clicked.attr('notvalidatefields') !== 'true') ){

						validate = true;

					}else if (p.clicked.is('[notvalidatefields]') && p.clicked.attr('notvalidatefields') === 'true'){

						validate = false;
					}
				}

				form.attr('validateCtrl',validate);

				form.attr('action',action).submit();

			}catch(e){
				console.log(e);
			}

			return false;
		};
		const getParameterSymbol = function(url){

			let symb = "&";

			if(url.indexOf('?') === -1)
				symb = '?';

			return symb;
		};
		const setTargetParameter = function(url){

			if(url){
				const localHostName = location.hostname,
					urlHostName = $.IGRP.utils.url.getHostName(url);

				if(url.indexOf('target=_blank') === -1 && localHostName === urlHostName){
					const symb = getParameterSymbol(url);
					url+=symb+'target=_blank';
				}
			}
			return url;
		};
		let form;

		let confirmText = '';

		const ev = $.IGRP.events;

		ev.declare( ['target-click','submit-ajax','submit','before-change','element-transform'] );

		//confirm
		const confirm = function (p) {

			setConfirmModal(function () {

				window.location.replace(p.url);

			}, p);

			return false;
		};
		//close
		const close = function () {

			window.opener = top;

			window.close();

			return false;
		};
		//back
		const back = function () {

			window.history.back();

			return false;
		};

		//alert_submit
		const alert_submit = function (p) {

			setConfirmModal(function () {
				submit(p);
			}, p);

			return false;
		};
		//submit form
		const submit_form = function (p) {

			$.IGRP.utils.clearSubmittables();

			const parent = p.clicked && p.clicked[0] ? $(p.clicked.parents('.gen-container-item')[0]) : false,

				actionURL = p.url || $("input[name='p_env_frm_url']").val() || window.location.href,

				sform = parent && parent.find('[role="form"]')[0] ? parent.find('[role="form"]') : $.IGRP.utils.getForm(),

				fields = $.IGRP.utils.getFieldsValidate(sform);
			let //$('input[required],select[required],textarea[required]',form).not('.no-validation'),

				validate;
			const action = $.IGRP.utils.getSubmitParams(actionURL, p.form, p.scrollTo);

			fields.addClass('submittable');

			if (p.clicked && p.clicked[0] && p.clicked.is('[notvalidatefields]') && p.clicked.attr('notvalidatefields') === 'true')
				validate = false;
			else
				validate = true;

			if (parent.parents('.gen-tab-holder')[0]) {
				const tab = parent.parents('.gen-tab-holder').first(),
					tabname = tab.attr('item-name'),
					tabCtrl = $('.' + tabname + 'Ctrl');
				tabCtrl.addClass('submittable');
			}

			try {

				form.attr('validateCtrl', validate);

				form.attr('action', action).submit();

			} catch (e) {
				console.log(e);
			}

			return false;
		};

		const _submit_popup = function (p) {

			const valid = p?.validate ? p.validate : p.fields.valid();

			if (valid) {

				clearErrors(form);

				form.attr({'target': 'winIGRP', 'action': p.url});

				$.IGRP.utils.openWin({
					url: p.url,
					width: 980,
					height: 520,
					win: 'winIGRP'
				});

				form.submit().removeAttr('target action');
			}
		};

		//submit_popup
		const submit_popup = function (p) {

			p.fields = $.IGRP.utils.getFieldsValidate(); //$('input,select,textarea',form).not('.no-validation');

			_submit_popup(p);

			return false;
		};

		var clearErrors = function (f) {
			$("label.error",f).hide();
			$(".error",f).removeClass("error");
		}

		//submit ajax
		const submit_ajax = function (p) {

			p.clicked.attr("disabled", "disabled");

			const sform  = $.IGRP.utils.getForm(),
				fields   = $.IGRP.utils.getFieldsValidate(sform),
				action   = $.IGRP.utils.getUrl(
					$.IGRP.utils.getSubmitParams(p.url, sform, p.scrollTo)
				),
				events   = p.clicked[0].events,
				valid    = p?.validate ? p.validate : fields.valid();

			if (valid) {

				clearErrors(sform);

				ev.execute('submit-ajax', {
					clicked : p.clicked,
					url     : action,
					valid   : valid
				});

				// ── Calcular nodes ANTES do pedido para poder mostrar loading ──────────
				const hasRefreshAttr = p.clicked[0].hasAttribute("refresh-components"),
					refreshComps     = hasRefreshAttr ? p.clicked.attr("refresh-components") : null;

				let nodes = (hasRefreshAttr && refreshComps) ? refreshComps.split(',') : [];

				if (!nodes[0]) {
					$('.table, .IGRP-highcharts', sform).each(function (id, el) {
						nodes.push($(el).parents('.gen-container-item').attr('item-name'));
					});
				}

				// ── Mostrar loading em cada node alvo ANTES do pedido AJAX ────────────
				nodes.forEach(function(nodeName) {
					$.IGRP.utils.loading.showOnNode(
						$('.gen-container-item[item-name="' + nodeName + '"]')
					);
				});

				const arrayFiles = $.IGRP.utils.submitPage2File.getFiles(),
					pArrayItem   = sform.find('*').not(".notForm").serializeArray();

				if (events) {
					events.execute('before-submit_ajax', {
						pArrayItem : pArrayItem,
						clicked    : p.clicked,
						url        : action
					});
				}

				$.IGRP.utils.submitStringAsFile({
					pParam: {
						pArrayFiles : arrayFiles,
						pArrayItem  : pArrayItem
					},
					pUrl     : action,
					pNotify  : false,
					pComplete: function (resp) {

						if (resp.status !== 200) {
							$.IGRP.notify({
								message : 'Erro do servidor (' + resp.status + '). Verifique os logs do servidor.',
								type    : 'danger'
							});
							// ── Esconder loading em caso de erro HTTP ──────────────────
							nodes.forEach(function(nodeName) {
								$.IGRP.utils.loading.hideOnNode(
									$('.gen-container-item[item-name="' + nodeName + '"]')
								);
							});
							p.clicked.removeAttr("disabled");
							return;
						}

						const responseText = resp.response || resp.responseText || '';
						const xslURL = $.IGRP.utils.getXMLStylesheet(responseText);

						// ── Caminho XSL: afterSubmitAjax → XMLTransform gere o seu próprio loading ──
						if (xslURL) {
							// Esconder o nosso loading antes — XMLTransform vai criar o dele
							nodes.forEach(function(nodeName) {
								$.IGRP.utils.loading.hideOnNode(
									$('.gen-container-item[item-name="' + nodeName + '"]')
								);
							});
							try {
								const xml = resp.responseXML || $($.parseXML(responseText));
								$.IGRP.utils.afterSubmitAjax({
									xml     : xml,
									clicked : p.clicked,
									sform   : sform
								});
							} catch (e) {
								p.clicked.removeAttr("disabled");
							}
							return;
						}

						// ── Caminho HTML: transformXMLNodes → _applyHtmlNodes esconde o loading ──
						if (nodes[0]) {
							$.IGRP.utils.transformXMLNodes({
								nodes   : nodes,
								rawHtml : responseText,
								success : function (c) {
									if ($.IGRP.components.tableCtrl && $.IGRP.components.tableCtrl.resetTableConfigurations)
										$.IGRP.components.tableCtrl.resetTableConfigurations(c.itemHTML);
								},
								error: function () {
									nodes.forEach(function(nodeName) {
										$.IGRP.utils.loading.hideOnNode(
											$('.gen-container-item[item-name="' + nodeName + '"]')
										);
									});
								}
							});
						}

						$.IGRP.utils.message.handleXML(responseText);

						ev.execute('submit-ajax-complete', {
							clicked : p.clicked,
							url     : action,
							valid   : valid
						});

						if (events) {
							events.execute('success-submit_ajax', {
								clicked : p.clicked,
								url     : action,
								valid   : valid
							});
						}

						$.IGRP.events.execute('submit-complete', { clicked: p.clicked, valid: valid });
						p.clicked.removeAttr("disabled");
					}
				});

			} else {
				$.IGRP.components.form.hasFieldsError();
				p.clicked.removeAttr("disabled");
			}
		};

		const listAssociation = function (p) {

			const clicked = p.clicked;

			const clickedID = clicked.attr('id');

			const sourceInput = $('.list-association-source [name*="p_' + clickedID + '_association_rel"]');

			if (sourceInput[0]) {

				const ListSource = sourceInput.parents('.list-association-source').first();

				$.IGRP.components.ListAssociation.set({

					source: ListSource,

					target: p.clicked.parents('.gen-container-item[item-name]'),

					row: p.clicked.parents('tr').first(),

					clicked: p.clicked

				});

			}

			return false;

		};

		//submit not validate
		const submit_notvalidate = function (p) {

			p.validate = true;

			submitpage2file(p);

			return false;
		};

		//var associatedList

		var submitpage2file = function(p){

			p.clicked.attr('disabled','disabled');

			const sform = $.IGRP.utils.getForm(),
				fields = $.IGRP.utils.getFieldsValidate(sform),
				events = p.clicked[0].events,
				valid = p?.validate ? p.validate : fields.valid();

			if (valid) {

				$.IGRP.utils.loading.show();

				clearErrors(sform);

				if(events){
					events.execute('before-submitpage2file',{
						fields  : fields,
						clicked : p.clicked,
						url     : p.url
					});
				}

				$.IGRP.utils.submitPage2File.onSubmit({
					url         : $.IGRP.utils.getUrl(p.url) + 'ir_cf=xml',
					serialize   : sform,
					notify      : false,
					complete    : function(resp){

						if(resp){
							//$.IGRP.utils.message.handleXML(resp.responseXML);

							const xml = resp.responseXML || $($.parseXML(resp.response));

							$.IGRP.utils.afterSubmitAjax({
								xml     : xml,
								clicked : p.clicked,
								sform   : sform
							});

							if(events){
								events.execute('success-submitpage2file',{
									resp : resp
								});
							}
						}

						p.clicked.removeAttr('disabled');

						$.IGRP.utils.loading.hide();
					}
				});

				if(events){
					events.execute('after-submitpage2file',{
						fields  : fields,
						clicked : p.clicked,
						url     : p.url
					});
				}
			} else {
				p.clicked.removeAttr('disabled');

				$.IGRP.components.form.hasFieldsError();
			}
		};


		//filter
		const filter = function (p) {

			const filterLetter = p.url.split("=");

			const actionURL = $("input[name='p_env_frm_url']").val() || window.location.href;

			const action = $.IGRP.utils.getSubmitParams(actionURL, form, p.scrollTo);

			const table = $(p.clicked.parents('.gen-container-item')[0]);

			const tableName = table.attr('item-name');

			/*if($('input[name="'+filterLetter[0]+'"]')[0])
				$('input[name="'+filterLetter[0]+'"]').remove();

			$.IGRP.utils.createHidden({
				name  : filterLetter[0],
				value : filterLetter[1]
			});*/

			$.IGRP.utils.transformXMLNodes({
				nodes: [tableName],
				url: $.IGRP.utils.getUrl(action) + filterLetter[0] + '=' + filterLetter[1],
				data: form.serialize(),
				success: function (c) {
					const table = $('.gen-container-item[item-name="' + tableName + '"]');

					if ($.IGRP.components.tableCtrl && $.IGRP.components.tableCtrl.resetTableConfigurations)
						$.IGRP.components.tableCtrl.resetTableConfigurations(table);

					$('.igrp-table-filter [filter-item="' + filterLetter[1] + '"]', table).addClass('active');

				},

				error: function () {
					console.log('filter error line 409 IGRP.targets.js')
				}

			});

			/*submit({
				url      : actionURL,
				validate : false
			});*/

			return false;
		};

		//self
		const _self = function (p) {

			$.IGRP.utils.loading.show();

			let url = p.url,
				param = '';

			if ($('input.menuCtrl')[0]) {
				param = $('input.menuCtrl').serialize();

				if (param)
					url = $.IGRP.utils.getUrl(url) + param;
			}

			window.location.href = url;

			return false;
		};
		//self
		const _link = _self;
		//specific
		const specific = function (p) {
			_self(p);
			return true;
		};

		const getClickedName = function (clicked) {
			let name = '_blank';

			if ($(clicked)[0]) {

				const element = $(clicked).parents('li');

				if (element[0]) {
					const col = $('td:first', element.parents('tr:first'));

					name = element.is('[id]') ? element.attr('id') : element.attr('trel');

					name = col[0] ? name + col.attr('data-row') : name;
				} else
					name = $(clicked).attr('position');
			}

			return name;
		};

		//new tab
		const _newtab = function (p) {
			const name = getClickedName(p.clicked);

			window.open(p.url, name);

			return false;
		};

		const submitNewtab = function (p) {
			const name = getClickedName(p.clicked);

			const fields = $.IGRP.utils.getFieldsValidate();

			const valid = p?.validate ? p.validate : fields.valid();

			if (valid) {

				fields.addClass('submittable');

				form.attr({'target': name, 'action': p.url});

				form.submit().removeAttr('target action');

			}

			return false;
		};

		//blank (popup)
		const _blank = function (p) {
			const d = new Date();
			$.IGRP.utils.openWin({
				url: setTargetParameter(p.url),
				width: 980,
				height: 520,
				win: 'IGRP-' + d.getMilliseconds()
			});
			return false;
		};

		//_openclose (popup open and automatic close)
		const _openclose = function (p) {

			form.attr({'target': 'IGRP-openclose', 'action': p.url});

			const myWindow = $.IGRP.utils.openWin({
				url: p.url,
				width: 30,
				height: 30,
				win: 'IGRP-openclose'
			});

			form.submit().removeAttr('target action');

			setTimeout(function () {
				myWindow.close();
			}, 6000);

			return false;
		};

		//export all - table
		const exportAll = function (p) {
			console.log('EXPORT ALL')
			return false;
		};

		//blank (popup)

		const modal = function (p) {

			const url = setTargetParameter(p.url);

			if (p.clicked && p.clicked.attr('close') && p.clicked.attr('close').indexOf('refresh') >= 0) {

				mWindow = mWindow ? mWindow : window;

				mUrl = url;
			}

			$.IGRP.components.iframeNav.set({
				url: url,
				clicked: p.clicked
			});

			return false;

		};

		const right_panel = function (p) {

			const url = setTargetParameter(p.url);

			p.url = url;

			if (p.clicked && p.clicked.attr('close') && p.clicked.attr('close').indexOf('refresh') >= 0) {

				mWindow = window;
				mUrl = url;
			}

			$.IGRP.components.rightPanel.set(p);

			return false;
		};

		const right_panel_submit = function (p) {

			if (p.clicked && p.clicked.attr('close') && p.clicked.attr('close').indexOf('refresh') >= 0)
				mWindow = window;

			p.url = setTargetParameter($.IGRP.utils.getUrl(p.url) + form.serialize());

			$.IGRP.components.rightPanel.set(p);

			return false;
		};

		const mpsubmit = function (p) {

			let fields = $.IGRP.utils.getFieldsValidate(),

				auxParent = p.clicked.parents('table tbody tr')[0] ? '' : form,

				valid = auxParent !== '' ? (p?.validate ? p.validate : fields.valid()) : true;

			if (valid) {

				clearErrors(form);

				$.IGRP.events.execute('submit', {
					valid: valid,
					fields: fields,
					event: p.event,
					clicked: p.clicked,
					target: p.target
				});

				const formData = auxParent !== '' ? form.serialize() : '';

				if (p.clicked && p.clicked.attr('close') && p.clicked.attr('close').indexOf('refresh') >= 0)
					mWindow = window;

				$.IGRP.components.iframeNav.set({
					url: setTargetParameter($.IGRP.utils.getUrl(p.url) + formData),
					clicked: p.clicked
				});
			}

			return false;
		};

		const modalpopup = modal;

		var setConfirmModal = function(onClick,p){

			const holder = $(p.clicked).parents('tr:first');
			let confirmText = '';

			if(holder[0]){
				confirmText = $('#confirm-text').text();
				confirmText.split(' ').forEach(function(str){
					if(str.indexOf('{') !== -1){
						const e = str.substring(1, (str.length - 1)),
							text = $('td[item-name="' + e + '"] span', holder).text();

						confirmText = confirmText.replace(str,text);
					}
				});
			}

			if($(p.clicked).is('[label-confirm]')){

				const labelConfirm = $(p.clicked).attr('label-confirm');

				confirmText = labelConfirm ? labelConfirm : confirmText;
			}


			$.IGRP.components.globalModal.set({
				rel    : 'confirm-target',
				content: confirmText,
				buttons: [
					{
						class   :'success',
						icon    :'check',
						text    :'Confirmar',
						onClick :function(e){
							try{ onClick(); }catch(err){ console.log(err); }
							$.IGRP.components.globalModal.hide();
							return false;
						}
					},
					{
						class :'danger',
						icon  :'times',
						text  :'Cancelar',
						attr  :{
							"data-dismiss":"modal"
						}
					}
				]
			});
		};

		const changesrc = function (p) {

			const targetFields = p.clicked.attr('target-fields');

			if (targetFields) {

				const tfieldsArr = targetFields.split(',');

				tfieldsArr.forEach(function (f, i) {

					const holder = $('[item-name="' + f + '"]');

					const field = $('[src]', holder);

					field.attr('src', '');

					const fclone = field.clone();

					fclone.attr('src', p.url);

					field.replaceWith(fclone);

					$.IGRP.components.iframes.init(holder);

				});
			}
		};

		const closerefresh = function (p) {

			try {

				//var popup 	= window.opener ? true : false,

				let _window = window.parent ? window.parent : window.opener,
					url = null;

				_window = _window.frames['head_filho'] || _window;

				if (mWindow) {
					_window = mWindow;

					//popup 	= false;
					mWindow = null;

					if (mUrl) {
						url = mUrl;
						mUrl = null;
					}
				}

				/*if(popup)
					close();*/

				_window.$.IGRP.targets.submit.action({
					url: $('#p_env_frm_url', $(_window.document.forms[0])).val() || url,
					validate: false
				});

			} catch (e) {
				console.log(e);
			}
		};

		const gisViewCoords = function (p) {

			const url = setTargetParameter(p.url),

				row = p.clicked.parents('tr').first(),

				map = p.clicked.attr('map-name'),

				propertiesNames = p.clicked.attr('properties'),

				coords = p.clicked.attr('coordinates'),

				properties = row[0] ? $.IGRP.components.tableCtrl.exportRow(row, propertiesNames) : {},

				latLngArr = coords ? coords.split(',') : null,

				latLng = latLngArr ? [latLngArr[0] * 1, latLngArr[1] * 1] : null,

				mapSettings = {

					id: map,

					fullscreen: true,

					graphics: [

						{

							infoWindow: true,

							features: [

								{

									properties: properties,

									geometry: {

										type: 'Point',

										coordinates: latLng

									}

								}
							]

						}

					]

				};

			$.IGRP.components.iframeNav.set({

				url: url,

				clicked: p.clicked,

				params: {

					gis_map_settings: mapSettings

				}

			});

			return false;
		};

		const gisGetCoords = function (p) {

			const url = setTargetParameter(p.url),

				map = p.clicked.attr('map-name'),

				inputName = p.clicked.attr('input-name'),

				latLngVal = $('[name="' + inputName + '"]').val(),

				latLngArr = latLngVal ? latLngVal.split(',') : null,

				latLng = latLngArr ? [latLngArr[0] * 1, latLngArr[1] * 1] : null,

				mapSettings = {

					id: map,

					fullscreen: true,

					widgets: [

						{

							type: 'getcoordinates',

							title: 'Get Coordinates',

							active: 'true',

							control: {

								button: false

							},

							html: true,

							js: true,

							position: 'top',

							data: {

								parent_field_name: inputName,

								latLng: latLng

							}

						}

					]

				};

			if (p.clicked && p.clicked.attr('close') && p.clicked.attr('close').indexOf('refresh') >= 0)

				mWindow = window;

			//url = url+'&gis_map_settings='+encodeURI(JSON.stringify( mapSettings ));

			$.IGRP.components.iframeNav.set({

				url: url,

				clicked: p.clicked,

				params: {

					gis_map_settings: mapSettings

				}

			});

			return false;
		};

		const download = function (p) {

			p.clicked.attr("disabled", "disabled");

			form.addClass('download');

			$.IGRP.targets.submit.action({
				url: p.url,
				validate: false,
				clicked: p.clicked
			});

			setTimeout(function () {

				p.clicked.removeAttr("disabled");

				form.removeClass('download');

			}, 500);
		};

		changesrc.showContents = function(holder){

			setTimeout(function(){

				$.IGRP.utils.loading.hide(holder);

			},300);
		};

		const sharpadbclient = function (p) {
			if ($.IGRP.components.sharpadbclient.run)
				$.IGRP.components.sharpadbclient.run(p);
		};

		const handleXMLMessages = function (xml) {

			let alert;
			let debug;
			try {

				alert = '';
				debug = '';

				$.each($(xml).find('messages message'), function (i, row) {

					let type = $(row).attr('type');

					if (type !== 'debug' && type !== 'confirm') {

						type = type === 'error' ? 'danger' : type;

						alert += $.IGRP.utils.message.alert({
							type: type,
							text: $(row).text()
						});

					} else if (type === 'debug') {
						debug += '<li value="' + $(row).text() + '">' +
							$.IGRP.utils.htmlDecode($(row).text()) +
							'</li>';
					}
				});

			} catch (err) {

				console.log(err)
			}


			$('.igrp-msg-wrapper').html(alert);

			$('#igrp-debugger .igrp-debug-list').html(debug);
		};

		const configTargetsEvents = function () {
			//submit ajax
			$.each($('a[target], button[target]'), function (i, e) {
				e.events = $.EVENTS(['submit-ajax-complete', 'submit-ajax-error']);

				const target = $(e).attr('target');

				e.events.declare(['before-' + target, 'success-' + target, 'after-' + target]);
			});
		};

		const remoteList = function (p) {

		};

		const formListLookup = function (p) {

			try {

				const table = $('#igrp-contents table').first();

				if (table[0]) {

					const selecteds = $('.checkdcontrol', table).filter(':checked'),

						Arr = [];
					let form = null,

						target = null;
					const field = null;

					selecteds.each(function (i, e) {

						const tr = $(e).parents('tr'),

							object = tr,

							paramsCount = 1 * tr.attr("CTX_PARAM_COUNT") + 1,

							formName = tr.attr("CTX_FORM") ? tr.attr("CTX_FORM") : 'formular_default',

							formIdx = tr.attr("CTX_FORM_IDX") ? parseInt(tr.attr("CTX_FORM_IDX")) : 0;

						form = window.opener ? window.opener.document.forms[formName] : window.parent.document.forms[formName];

						let list;
						if (form) {

							list = {};

							for (let i = 1; i < paramsCount; i++) {

								const vOp = object.attr("CTX_P" + i).split("=");


								if (vOp[0]) {

									const name = vOp[0].replace("p_", "").replace("_fk", ""),

										value = vOp[1],

										inputField = $('*[name="p_' + name + '_fk"]', form);

									if (!target || !target[0])

										target = inputField.parents('table').first();

									list[name] = value;

								}

							}

							Arr.push(list);

						}

					});

					if (target && target[0] && target[0]._import) {

						const merge = target.parents('.box').first().hasClass('merge-import-data');

						target[0]._import(Arr, merge);

					}

					if (window.parent)
						window.parent.$.IGRP.components.iframeNav.hide();

					if (window.opener)
						window.close();

				}

			} catch (error) {

				console.log(error);

			}

			return false;

		};


		const signerBeforeSubmit = function (p) {
			let sform = $.IGRP.utils.getForm(),
				fields = $.IGRP.utils.getFieldsValidate(sform),
				action = $.IGRP.utils.getSubmitParams(p.url, sform, p.scrollTo),
				events = p.clicked[0].events,
				valid = p?.validate ? p.validate : fields.valid();

			if (valid) {
				if ($.IGRP.components?.nosicaSigner) {
					if (events) {
						events.execute('before-signer_before_submit', {
							pArrayItem: fields,
							clicked: p.clicked,
							url: action
						});
					}
					//p.url = action;

					$.IGRP.components.nosicaSigner.signerBeforeSubmit(p);
				}
			}
		};

		const signerBeforeDownload = function (p) {

			if ($.IGRP.components?.nosicaSigner) {
				$.IGRP.components.nosicaSigner.signerBeforeDownload(p);
			}
		};


		$.IGRP.targets = {

			void  : {

				label : 'Void',

				action : function(){
					return false;
				}

			},

			download  : {

				label : 'Download',

				action : download,

				type  : 'submit'

			},

			confirm      : {

				label  : 'Confirmar',

				action : confirm

			},

			submit       : {

				label : 'Submit',

				action : submit,

				type  : 'submit'

			},
			modal 	     : {

				label : 'Modal',

				action : modal

			},

			mpsubmit   : {

				label : 'Submit Modal',

				action : mpsubmit,

				type  : 'submit'

			},
			right_panel 	     : {

				label : 'Right Panel',

				action : right_panel

			},
			right_panel_submit   : {

				label : 'Submit Right Panel',

				action : right_panel_submit

			},
			_blank       : {

				label : 'Popup',

				action : _blank

			},

			formListLookup : {

				label : 'Set FormList Values',

				action : formListLookup

			},

			listAssociation : {

				label : 'List Association',

				action : listAssociation

			},

			submit_popup : {

				label : 'Submit Popup',

				action : submit_popup,

				type  : 'submit'

			},
			submit_form  : {

				label : 'Submit Form',

				action : submit_form,

				type  : 'submit'

			},

			submit_ajax  : {

				label : 'Submit Ajax',

				action : submit_ajax,

				type  : 'submit'

			},

			submit_notvalidate : {
				label : 'Submit Not Validate',

				action : submit_notvalidate
			},

			submitpage2file : {
				label : 'Submit Page to File',

				action : submitpage2file,

				type  : 'submit'
			},

			alert_submit : {

				label : 'Alert Submit',

				action : alert_submit,

				type  : 'submit'

			},

			signer_before_submit : {
				label : 'Signer Before Submit',

				action : signerBeforeSubmit,

				type   : 'submit'
			},

			signer_before_download : {
				label : 'Signer Before Download',

				action : signerBeforeDownload
			},

			_link       : {

				label : 'Link',

				action : _link,

				selectable : false

			},

			'gis:getCoordinates' : {

				label : 'Get Coordinates',

				action : gisGetCoords
			},

			'gis:viewCoordinates' : {

				label : 'View Coordinates',

				action : gisViewCoords
			},

			_openclose 	: {

				label 	: 'Popup Open Close',

				action : _openclose

			},


			filter       : {

				label : 'Filter',

				action : filter,

				selectable : false

			},

			_self        : {

				label : 'Self',

				action : _self

			},

			sharpadbclient: {
				label: 'Sharp Adb Client',

				action: sharpadbclient
			},

			specific     : {

				label : 'Specific',

				action : specific,

				selectable : false

			},

			_newtab      : {

				label : 'New Tab',

				action : _newtab

			},

			submitNewtab : {

				label : 'Submit New Tab',

				action : submitNewtab

			},

			/*exportall    : {

				label : 'Export All',

				action : exportAll

			},*/


			_close       : {

				label  : 'Close',

				action : close

			},

			closerefresh : {

				label  : 'Close and Refresh Parent',

				action : closerefresh

			},

			_back        : {

				label  : 'Back',

				action : back

			},


			changesrc    : {

				label : 'Change Src',

				action : changesrc

			}/*,

			remotelist    : {

				label : 'Remote Lista',

				action : remoteList

			}*/
		};


		$.IGRP.on('init',function(){

			form    = $.IGRP.utils.getForm();

			doc 	    = $(document);

			confirmText = $('#confirm-text').text();

			let target = '_blank',

				_this = null;

			configTargetsEvents();

			/* target clicks controller */
			doc.on('click','a[target], button[target], [href][target]',function(e){

				e.preventDefault();

				target       	= $(this).attr('target')  ? $(this).attr('target'): '_blank';

				const url = $(this).attr('fw_href') ? $(this).attr('fw_href') : $(this).attr('href');

				const objTarget = $.IGRP.targets[target];

				const targetAction = objTarget?.action ? objTarget.action : _blank,

					validate = !!($(this).is('[notvalidatefields]') && $(this).attr('notvalidatefields') === 'true');

				_this 	     	 = $(this);

				// reCAPTCHA and the signed page value are added to every POST by IGRPPublicGuard (end of this file)

				ev.execute('target-click',{
					target  : target,
					url: url,
					clicked : _this,
					validate : validate
				});

				$.IGRP.store.set({
					name : 'target-clicked',
					value: target
				});

				return targetAction({
					url      : url,
					target   : target,
					clicked  : _this,
					event 	 : e,
					validate : validate
				});
			});


			/*form submit controller */
			form.on('submit',function(e){

				const validate = form.attr('validateCtrl'),
					fields = $.IGRP.utils.getFieldsValidate(),
					vfields = fields.filter('.submittable');
				let //form.find('.submittable'),//$.IGRP.utils.getFieldsValidate(),
					canSubmit = true;

				if(validate !== 'false')
					canSubmit = vfields.valid({
						exclude: '.no-validation, .IGRP_checkall' //hack for separator list on submit fields from form.
					}) === 1;


				const eventCB = $.IGRP.events.execute('submit', {
					valid: canSubmit,
					fields: fields,
					event: e,
					clicked: _this,
					target: target
				});

				canSubmit = eventCB === false ? false : canSubmit;

				if (canSubmit){

					if(!form.attr('target') && !form.hasClass('download'))

						$.IGRP.utils.loading.show();
				}
				else
					$.IGRP.components.form.hasFieldsError();

				//return false;
				return canSubmit;

			});

			//set targets on IGRP defaults
			/*var r = [];

			for(var t in $.IGRP.targets){

				r.push({
					value : t,
					label : $.IGRP.targets[t].label
				});

			}

			$.IGRP.defaults.buttons.targets = r;*/

			setTimeout(function(){

				$.IGRP.store.unset('target-clicked')

			},200);



		});
	}
})($);

/*
 * Public pages (anonymous visitor): every POST to this site carries the signed page value, and a
 * reCAPTCHA token when the server needs one. The server (PublicPostGuard) then keeps the visitor's
 * session verified for a while, so Google is asked about once per visit, not once per request.
 * Covers jQuery/plain XMLHttpRequest calls and normal form posts.
 */
(function(){
	if (window.IGRPPublicGuard || typeof XMLHttpRequest === 'undefined' || typeof HTMLFormElement === 'undefined')
		return;

	const isPublicPage = function(){ return typeof ispublic !== 'undefined' && String(ispublic) === '1'; };
	const pageToken    = function(){ return typeof igrpPageToken !== 'undefined' && igrpPageToken ? String(igrpPageToken) : ''; };
	const siteKey      = function(){ return typeof rekey !== 'undefined' && rekey ? String(rekey) : ''; };
	const reuseMs      = function(){
		return (parseInt(typeof igrpRecaptchaReuse !== 'undefined' ? igrpRecaptchaReuse : '0', 10) || 0) * 1000;
	};

	const notifyFailure = function(err){
		console.error('[IGRP] reCAPTCHA execute failed', err);
		if (window.$ && $.IGRP && $.IGRP.notify)
			$.IGRP.notify({
				message : 'Não foi possível validar o reCAPTCHA. Tente novamente mais tarde ou contacte o administrador do sistema.',
				type    : 'danger'
			});
	};

	const guard = {
		verifiedAt  : 0,
		lastContact : Date.now(),

		applies : function(url){
			if (!isPublicPage() || (!pageToken() && !siteKey()))
				return false;
			try {
				return new URL(url || window.location.href, window.location.href).origin === window.location.origin;
			} catch (e) {
				return false;
			}
		},

		// a token is needed the first time, and again once the session may have expired on the server
		needsToken : function(){
			return !!siteKey() && typeof grecaptcha !== 'undefined'
				&& (!guard.verifiedAt || Date.now() - guard.lastContact > reuseMs());
		},

		// cb(token), or cb(null) when no token is needed or reCAPTCHA failed (the server decides then)
		getToken : function(action, cb){
			if (!guard.needsToken())
				return cb(null);
			// cb runs exactly once; a key Google rejects makes execute() throw instead of rejecting,
			// and a blocked or slow api.js may never call ready(), so never let the request wait forever
			let done = false;
			const finish = function(token, err){
				if (done)
					return;
				done = true;
				clearTimeout(timer);
				if (token)
					guard.verifiedAt = guard.lastContact = Date.now(); // reset below if the server refuses it
				else
					notifyFailure(err);
				cb(token || null);
			};
			const timer = setTimeout(function(){ finish(null, new Error('reCAPTCHA timeout')); }, 10000);
			try {
				grecaptcha.ready(function(){
					try {
						grecaptcha.execute(siteKey(), { action : String(action || 'post').replace(/[^A-Za-z_\/]/g, '_') })
							.then(function(token){ finish(token); }, function(err){ finish(null, err); });
					} catch (err) {
						finish(null, err);
					}
				});
			} catch (err) {
				finish(null, err);
			}
		},

		answered : function(status, recaptchaRequired){
			if (recaptchaRequired)
				guard.verifiedAt = 0;
			else if (status > 0 && status < 400)
				guard.lastContact = Date.now();
		}
	};
	window.IGRPPublicGuard = guard;

	/* XMLHttpRequest (jQuery ajax and plain XHR) */
	const xhrProto = XMLHttpRequest.prototype,
		xhrOpen    = xhrProto.open,
		xhrSend    = xhrProto.send,
		xhrAbort   = xhrProto.abort;

	xhrProto.open = function(method, url, async){
		this._igrpGuard = { post : String(method).toUpperCase() === 'POST', url : url, async : async !== false };
		return xhrOpen.apply(this, arguments);
	};

	xhrProto.abort = function(){
		if (this._igrpGuard)
			this._igrpGuard.aborted = true;
		return xhrAbort.apply(this, arguments);
	};

	xhrProto.send = function(){
		const xhr = this, info = xhr._igrpGuard, args = arguments;
		if (!info || !info.post || !guard.applies(info.url))
			return xhrSend.apply(xhr, args);

		if (pageToken())
			xhr.setRequestHeader('X-IGRP-Page-Token', pageToken());
		xhr.addEventListener('loadend', function(){
			guard.answered(xhr.status, xhr.status === 403 && xhr.getResponseHeader('X-IGRP-Recaptcha') === 'required');
		});

		if (!info.async || !guard.needsToken())
			return xhrSend.apply(xhr, args);

		// wait for the token, then send (callers already attached their handlers)
		guard.getToken('remote', function(token){
			if (info.aborted)
				return;
			if (token)
				xhr.setRequestHeader('X-IGRP-Recaptcha-Token', token);
			xhrSend.apply(xhr, args);
		});
	};

	/* normal form posts: form.submit() from scripts and submits from the user */
	const setHidden = function(form, name, value){
		let input = form.querySelector('input[name="' + name + '"]');
		if (!input) {
			input = document.createElement('input');
			input.type = 'hidden';
			input.name = name;
			form.insertBefore(input, form.firstChild);
		}
		input.value = value;
		input.classList.add('submittable');
	};

	const isGuardedForm = function(form){
		return form && String(form.method).toUpperCase() === 'POST' && guard.applies(form.getAttribute('action') || window.location.href);
	};

	// done() is called right away when no reCAPTCHA token is needed
	const prepareForm = function(form, done){
		if (pageToken())
			setHidden(form, 'igrp-page-token', pageToken());
		if (!guard.needsToken())
			return done();
		guard.getToken('submit', function(token){
			if (token)
				setHidden(form, 'recaptcha-token', token);
			done();
		});
	};

	const formSubmit = HTMLFormElement.prototype.submit;
	HTMLFormElement.prototype.submit = function(){
		const form = this;
		if (!isGuardedForm(form))
			return formSubmit.apply(form, arguments);
		prepareForm(form, function(){ formSubmit.call(form); });
	};

	document.addEventListener('submit', function(e){
		const form = e.target;
		if (e.defaultPrevented || !isGuardedForm(form))
			return;
		if (!guard.needsToken())
			return prepareForm(form, function(){});
		e.preventDefault();
		prepareForm(form, function(){ formSubmit.call(form); });
	});
})();
